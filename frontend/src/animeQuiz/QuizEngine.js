import {
  BASE_POINTS_BY_DIFFICULTY,
  CHALLENGE_PRESETS,
  DIFFICULTY_LEVELS,
  QUESTION_TYPES
} from './types.js'
import { DifficultyEvaluationService } from './DifficultyEvaluationService.js'
import { MediaCatalog } from './mediaCatalog.js'
import { QuestionManager } from './QuestionManager.js'
import { MusicStructureAnalyzer } from './MusicStructureAnalyzer.js'
import { PersistenceService } from './PersistenceService.js'
import { ChallengeScheduler } from './ChallengeScheduler.js'

export const SESSION_STATES = Object.freeze({
  IDLE: 'idle',
  CHALLENGE_INTRO: 'challenge_intro',
  PLAYING: 'playing',
  PAUSED: 'paused',
  FEEDBACK: 'question_feedback',
  COMPLETED: 'completed'
})

export const DEFAULT_SESSION_SETTINGS = Object.freeze({
  questionCount: 20,
  answerTimeSeconds: 30,
  questionCategory: QUESTION_TYPES.SONG,
  difficultyPreference: 'Automatic',
  challengePreset: CHALLENGE_PRESETS.NORMAL,
  allowSongReuse: false,
  hintsPerSession: {
    fiftyFifty: 3,
    lyricsHint: 3
  }
})

/**
 * Core single-player Anime Music Quiz state machine.
 */
export class QuizEngine {
  constructor({
    storage = null,
    mediaCatalog = null,
    difficultyService = null,
    structureAnalyzer = null,
    questionManager = null,
    persistenceService = null,
    challengeScheduler = null,
    playerManager = null
  } = {}) {
    this.mediaCatalog = mediaCatalog || new MediaCatalog(storage)
    this.difficultyService = difficultyService || new DifficultyEvaluationService(storage)
    this.structureAnalyzer = structureAnalyzer || new MusicStructureAnalyzer(storage)
    this.questionManager = questionManager || new QuestionManager(
      this.mediaCatalog,
      this.difficultyService,
      this.structureAnalyzer
    )
    this.persistenceService = persistenceService || new PersistenceService(storage)
    this.challengeScheduler = challengeScheduler || new ChallengeScheduler()
    this.playerManager = playerManager || null

    this.session = null
    this.timerId = null
    this.timerToken = 0
    this.listeners = new Set()
  }

  subscribe(fn) {
    this.listeners.add(fn)
    fn(this.getState())
    return () => this.listeners.delete(fn)
  }

  #emit() {
    const snapshot = this.getState()
    this.listeners.forEach((fn) => fn(snapshot))
  }

  getState() {
    if (!this.session) return null
    const q = this.session.questions[this.session.currentIndex] || null
    const activeChallenge = this.session.challengeSchedule?.[this.session.currentIndex] || null
    const nextQ = this.session.questions[this.session.currentIndex + 1] || null
    const nextMeta = nextQ && this.playerManager
      ? this.playerManager.preloadNextMetadata({
          id: nextQ.songId,
          videoUrl: nextQ.songSnapshot?.videoUrl,
          videoSourceType: nextQ.songSnapshot?.videoSourceType,
          clipStart: nextQ.clipStart,
          clipDuration: nextQ.clipDuration,
          segments: nextQ.segments
        })
      : nextQ
        ? {
            id: nextQ.songId,
            clipStart: nextQ.clipStart,
            clipDuration: nextQ.clipDuration,
            sourceType: nextQ.songSnapshot?.videoSourceType || '',
            segmentCount: nextQ.segments?.length || 1
          }
        : null

    return {
      ...this.session,
      currentQuestion: q,
      activeChallenge,
      nextQuestionMeta: nextMeta
    }
  }

  validateSettings(userConfig = {}) {
    return this.questionManager.validateSessionCapacity({
      requestedCount: userConfig.questionCount ?? DEFAULT_SESSION_SETTINGS.questionCount,
      difficultyPreference: userConfig.difficultyPreference ?? DEFAULT_SESSION_SETTINGS.difficultyPreference,
      allowSongReuse: Boolean(userConfig.allowSongReuse)
    })
  }

  startSession(userConfig = {}, { practiceQuestions = null } = {}) {
    this.stopTimer()

    const config = {
      ...DEFAULT_SESSION_SETTINGS,
      ...userConfig,
      answerTimeSeconds: Math.max(5, Math.min(120, Math.floor(Number(userConfig.answerTimeSeconds) || 30))),
      questionCount: Math.max(1, Math.min(500, Math.floor(Number(userConfig.questionCount) || 20))),
      hintsPerSession: {
        ...DEFAULT_SESSION_SETTINGS.hintsPerSession,
        ...(userConfig.hintsPerSession || {})
      }
    }

    const isPractice = Array.isArray(practiceQuestions) && practiceQuestions.length > 0
    const questions = isPractice
      ? practiceQuestions.map((q, idx) => ({ ...q, questionNumber: idx + 1 }))
      : this.questionManager.generateSessionQuestions({
          requestedCount: config.questionCount,
          answerTimeSeconds: config.answerTimeSeconds,
          difficultyPreference: config.difficultyPreference,
          allowSongReuse: Boolean(config.allowSongReuse)
        })

    const challengeSchedule = isPractice
      ? {}
      : this.challengeScheduler.schedule(questions.length, config.challengePreset)

    const initialStatus = challengeSchedule[0]
      ? SESSION_STATES.CHALLENGE_INTRO
      : SESSION_STATES.PLAYING

    this.session = {
      sessionId: `aq-sess-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
      status: initialStatus,
      config,
      questions,
      challengeSchedule,
      currentIndex: 0,
      quizScore: 0,
      challengeBonus: 0,
      streak: 0,
      bestStreak: 0,
      correctCount: 0,
      incorrectCount: 0,
      unansweredCount: 0,
      challengesPassed: 0,
      challengesTotal: Object.keys(challengeSchedule).length,
      hintsRemaining: {
        fiftyFifty: config.hintsPerSession.fiftyFifty,
        lyricsHint: config.hintsPerSession.lyricsHint
      },
      runtime: this.#createQuestionRuntime(questions[0], challengeSchedule[0], config),
      results: [],
      summary: null,
      isReviewPractice: isPractice
    }

    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return this.getState()
  }

  /**
   * Transitions from Special Round Announcement into active playback + countdown.
   * Ensures announcement time never consumes question time.
   */
  beginChallengeRound() {
    if (!this.session || this.session.status !== SESSION_STATES.CHALLENGE_INTRO) return false
    const q = this.session.questions[this.session.currentIndex]
    const ch = this.session.challengeSchedule?.[this.session.currentIndex] || null
    this.session.runtime = this.#createQuestionRuntime(q, ch, this.session.config)
    this.session.status = SESSION_STATES.PLAYING
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return true
  }

  restoreSavedSession() {
    this.stopTimer()
    const saved = this.persistenceService.loadActiveSession()
    if (!saved) return null
    this.session = saved
    if (this.session.status === SESSION_STATES.PLAYING && this.session.runtime?.locked) {
      this.session.status = SESSION_STATES.FEEDBACK
    }
    this.#emit()
    return this.getState()
  }

  hasSavedSession() {
    return this.persistenceService.loadActiveSession() !== null
  }

  discardSavedSession() {
    this.persistenceService.clearActiveSession()
  }

  #createQuestionRuntime(question, challenge, config) {
    let timeLimit = challenge?.timeLimitOverride || config.answerTimeSeconds
    if (!challenge && Array.isArray(question?.segments) && question.segments.length > 1) {
      const combined = question.segments.reduce((acc, s) => acc + (Number(s.duration) || 0), 0)
      if (combined > timeLimit) timeLimit = combined
    }
    return {
      questionId: question?.questionId,
      timeLimit,
      timeRemaining: timeLimit,
      locked: false,
      selectedAnswer: null,
      eliminatedChoices: [],
      lyricsHintRevealed: false,
      hintsUsedCount: 0,
      outcome: null
    }
  }

  startTimer(onTimeout = null) {
    this.stopTimer()
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING || this.session.runtime?.locked) {
      return false
    }

    const token = ++this.timerToken
    this.timerId = setInterval(() => {
      if (
        token !== this.timerToken ||
        !this.session ||
        this.session.status !== SESSION_STATES.PLAYING ||
        this.session.runtime?.locked
      ) {
        this.stopTimer()
        return
      }

      const next = Math.max(0, this.session.runtime.timeRemaining - 1)
      this.session.runtime.timeRemaining = next

      if (next <= 0) {
        this.stopTimer()
        const outcome = this.handleTimeout()
        onTimeout?.(outcome)
      } else {
        this.#emit()
      }
    }, 1000)

    return true
  }

  stopTimer() {
    this.timerToken += 1
    if (this.timerId) {
      clearInterval(this.timerId)
      this.timerId = null
    }
  }

  pauseSession() {
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING) return false
    this.stopTimer()
    this.session.status = SESSION_STATES.PAUSED
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return true
  }

  resumeSession() {
    if (!this.session || this.session.status !== SESSION_STATES.PAUSED) return false
    this.session.status = SESSION_STATES.PLAYING
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return true
  }

  useFiftyFiftyHint() {
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING) return false
    const rt = this.session.runtime
    if (!rt || rt.locked || rt.eliminatedChoices.length > 0 || this.session.hintsRemaining.fiftyFifty <= 0) {
      return false
    }

    const q = this.session.questions[this.session.currentIndex]
    const incorrect = q.choices.filter((c) => c !== q.correctAnswer)
    const removed = incorrect.sort(() => Math.random() - 0.5).slice(0, 2)
    if (removed.length < 2) return false

    rt.eliminatedChoices = removed
    rt.hintsUsedCount += 1
    this.session.hintsRemaining.fiftyFifty -= 1
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return true
  }

  useLyricsHint() {
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING) return false
    const rt = this.session.runtime
    const q = this.session.questions[this.session.currentIndex]
    if (
      !rt ||
      rt.locked ||
      rt.lyricsHintRevealed ||
      this.session.hintsRemaining.lyricsHint <= 0 ||
      !q?.hasLyricsHint ||
      !q?.lyricsHint
    ) {
      return false
    }

    rt.lyricsHintRevealed = true
    rt.hintsUsedCount += 1
    this.session.hintsRemaining.lyricsHint -= 1
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return true
  }

  submitAnswer(choice) {
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING) return null
    const rt = this.session.runtime
    if (!rt || rt.locked) return null
    if (rt.eliminatedChoices.includes(choice)) return null

    const q = this.session.questions[this.session.currentIndex]
    if (!q.choices.includes(choice)) return null

    return this.#finalizeQuestion({
      selectedAnswer: choice,
      statusOverride: null
    })
  }

  skipQuestion() {
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING) return null
    const rt = this.session.runtime
    if (!rt || rt.locked) return null

    return this.#finalizeQuestion({
      selectedAnswer: null,
      statusOverride: 'skipped'
    })
  }

  handleTimeout() {
    if (!this.session || this.session.status !== SESSION_STATES.PLAYING) return null
    const rt = this.session.runtime
    if (!rt || rt.locked) return null

    return this.#finalizeQuestion({
      selectedAnswer: null,
      statusOverride: 'unanswered'
    })
  }

  static calculateScore({
    isCorrect,
    difficultyLevel = DIFFICULTY_LEVELS.NORMAL,
    timeRemaining = 0,
    timeLimit = 30,
    hintsUsed = 0
  }) {
    if (!isCorrect) {
      return {
        basePoints: 0,
        speedBonus: 0,
        rawSpeedBonus: 0,
        hintPenaltyRatio: 0,
        totalPoints: 0
      }
    }

    const basePoints = BASE_POINTS_BY_DIFFICULTY[difficultyLevel] ?? BASE_POINTS_BY_DIFFICULTY[DIFFICULTY_LEVELS.NORMAL]
    const ratio = timeLimit > 0 ? Math.max(0, Math.min(1, timeRemaining / timeLimit)) : 0
    const rawSpeedBonus = Math.round(ratio * 100)
    const hintPenaltyRatio = Math.min(0.7, Math.max(0, hintsUsed) * 0.35)
    const speedBonus = Math.round(rawSpeedBonus * (1 - hintPenaltyRatio))

    return {
      basePoints,
      speedBonus,
      rawSpeedBonus,
      hintPenaltyRatio: Number(hintPenaltyRatio.toFixed(2)),
      totalPoints: basePoints + speedBonus
    }
  }

  #finalizeQuestion({ selectedAnswer, statusOverride }) {
    this.stopTimer()
    const rt = this.session.runtime
    rt.locked = true
    rt.selectedAnswer = selectedAnswer

    const q = this.session.questions[this.session.currentIndex]
    const challenge = this.session.challengeSchedule?.[this.session.currentIndex] || null
    const isCorrect = !statusOverride && selectedAnswer === q.correctAnswer
    const status = statusOverride || (isCorrect ? 'correct' : 'incorrect')

    const elapsed = statusOverride === 'unanswered'
      ? rt.timeLimit
      : Math.max(0.5, Number((rt.timeLimit - rt.timeRemaining).toFixed(1)))

    if (isCorrect) {
      this.session.streak += 1
      this.session.bestStreak = Math.max(this.session.bestStreak, this.session.streak)
      this.session.correctCount += 1
    } else {
      this.session.streak = 0
      if (status === 'incorrect') {
        this.session.incorrectCount += 1
      } else {
        this.session.unansweredCount += 1
      }
    }

    const points = QuizEngine.calculateScore({
      isCorrect,
      difficultyLevel: q.questionDifficultyLevel,
      timeRemaining: rt.timeRemaining,
      timeLimit: rt.timeLimit,
      hintsUsed: rt.hintsUsedCount
    })

    const challengeOutcome = challenge
      ? ChallengeScheduler.scoreChallenge({ challenge, isCorrect })
      : null

    this.session.quizScore += points.totalPoints
    if (challengeOutcome?.awardedBonus) {
      this.session.challengeBonus += challengeOutcome.awardedBonus
      this.session.challengesPassed += 1
    }

    this.difficultyService.recordOutcome({
      songId: q.songId,
      questionKey: q.questionKey,
      correct: isCorrect,
      responseTime: elapsed,
      hintsUsed: rt.hintsUsedCount,
      selectedChoice: selectedAnswer,
      scope: 'personal'
    })

    this.persistenceService.recordQuestionOutcome({
      song: q.songSnapshot,
      status,
      responseTime: elapsed,
      currentStreak: this.session.streak,
      challengePassed: challengeOutcome ? challengeOutcome.passed : null,
      challengeBonusAwarded: challengeOutcome?.awardedBonus || 0
    })

    const outcome = {
      questionId: q.questionId,
      questionNumber: q.questionNumber,
      songId: q.songId,
      song: q.songSnapshot,
      prompt: q.prompt,
      choices: q.choices,
      correctAnswer: q.correctAnswer,
      selectedAnswer,
      status,
      responseTime: elapsed,
      hintsUsed: rt.hintsUsedCount,
      difficultyLevel: q.questionDifficultyLevel,
      difficultyScore: q.questionDifficulty,
      points,
      challenge: challenge
        ? {
            id: challenge.id,
            name: challenge.name,
            icon: challenge.icon,
            ...challengeOutcome
          }
        : null
    }

    rt.outcome = outcome
    this.session.results.push(outcome)
    this.session.status = SESSION_STATES.FEEDBACK
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return outcome
  }

  nextQuestion() {
    if (!this.session) return null
    this.stopTimer()

    const nextIdx = this.session.currentIndex + 1
    if (nextIdx >= this.session.questions.length) {
      return this.completeSession()
    }

    const nextQ = this.session.questions[nextIdx]
    const nextChallenge = this.session.challengeSchedule?.[nextIdx] || null

    this.session.currentIndex = nextIdx
    this.session.runtime = this.#createQuestionRuntime(nextQ, nextChallenge, this.session.config)
    this.session.status = nextChallenge ? SESSION_STATES.CHALLENGE_INTRO : SESSION_STATES.PLAYING
    this.persistenceService.saveActiveSession(this.session)
    this.#emit()
    return this.getState()
  }

  completeSession() {
    if (!this.session) return null
    this.stopTimer()
    this.session.status = SESSION_STATES.COMPLETED

    const results = this.session.results
    const totalQuestions = this.session.questions.length
    const answered = results.filter((r) => r.status === 'correct' || r.status === 'incorrect')
    const avgResponseTime = answered.length > 0
      ? Number((answered.reduce((sum, r) => sum + r.responseTime, 0) / answered.length).toFixed(1))
      : 0

    const accuracy = totalQuestions > 0
      ? Math.round((this.session.correctCount / totalQuestions) * 100)
      : 0

    const byDifficulty = {
      [DIFFICULTY_LEVELS.EASY]: { total: 0, correct: 0, accuracy: 0 },
      [DIFFICULTY_LEVELS.NORMAL]: { total: 0, correct: 0, accuracy: 0 },
      [DIFFICULTY_LEVELS.HARD]: { total: 0, correct: 0, accuracy: 0 }
    }

    for (const r of results) {
      const bucket = byDifficulty[r.difficultyLevel]
      if (bucket) {
        bucket.total += 1
        if (r.status === 'correct') bucket.correct += 1
        bucket.accuracy = Math.round((bucket.correct / bucket.total) * 100)
      }
    }

    const summary = {
      sessionId: this.session.sessionId,
      totalQuestions,
      quizScore: this.session.quizScore,
      challengeBonus: this.session.challengeBonus,
      totalScore: this.session.quizScore + this.session.challengeBonus,
      correctCount: this.session.correctCount,
      incorrectCount: this.session.incorrectCount,
      unansweredCount: this.session.unansweredCount,
      accuracy,
      bestStreak: this.session.bestStreak,
      averageResponseTime: avgResponseTime,
      challengesTotal: this.session.challengesTotal || 0,
      challengesPassed: this.session.challengesPassed || 0,
      byDifficulty,
      incorrectQuestions: results.filter((r) => r.status !== 'correct'),
      allResults: results
    }

    this.session.summary = summary
    this.persistenceService.recordSessionComplete(summary)
    this.persistenceService.clearActiveSession()
    this.#emit()
    return summary
  }

  exitSession() {
    this.stopTimer()
    this.persistenceService.clearActiveSession()
    this.session = null
    this.#emit()
  }
}
