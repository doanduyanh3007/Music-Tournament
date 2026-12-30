import {
  CHALLENGE_PRESETS,
  CHALLENGE_TYPES,
  DEFAULT_SESSION_CONFIG,
  DIFFICULTY_LEVELS
} from './types.js'
import { DifficultyEvaluationService } from './DifficultyEvaluationService.js'
import { SongDatabaseService } from './songDatabase.js'
import { QuestionManager } from './QuestionManager.js'
import { ChallengeRegistry } from './ChallengeRegistry.js'
import { ChallengeRoundScheduler } from './ChallengeRoundScheduler.js'
import { ChallengeScoringService } from './ChallengeScoringService.js'
import { GameplayStatisticsService } from './GameplayStatisticsService.js'
import { SessionPersistenceService } from './SessionPersistenceService.js'
import { ViolationEvaluationService } from './ViolationEvaluationService.js'

/**
 * Core single-player Anime Music Quiz Engine.
 * Manages session lifecycle, question flow, single-submission lock,
 * timer guards, hints, Special Challenges, scoring, and persistence.
 */
export class QuizEngine {
  constructor({
    storage = null,
    songDatabase = null,
    difficultyService = null,
    statisticsService = null,
    persistenceService = null
  } = {}) {
    this.difficultyService = difficultyService || new DifficultyEvaluationService(storage)
    this.songDatabase = songDatabase || new SongDatabaseService(storage, this.difficultyService)
    this.questionManager = new QuestionManager(this.songDatabase, this.difficultyService)
    this.statisticsService = statisticsService || new GameplayStatisticsService(storage)
    this.persistenceService = persistenceService || new SessionPersistenceService(storage)
    this.violationService = new ViolationEvaluationService()

    this.timerInterval = null
    this.session = null
    this.listeners = new Set()
  }

  subscribe(fn) {
    this.listeners.add(fn)
    fn(this.getState())
    return () => this.listeners.delete(fn)
  }

  #emit() {
    const state = this.getState()
    this.listeners.forEach((fn) => fn(state))
  }

  getState() {
    if (!this.session) return null
    const q = this.session.questions[this.session.currentIndex] || null
    const activeChallenge = this.session.challengeSchedule[this.session.currentIndex] || null
    const nextQ = this.session.questions[this.session.currentIndex + 1] || null
    return {
      ...this.session,
      currentQuestion: q,
      nextQuestionMeta: this.questionManager.preloadNextMetadata(nextQ),
      activeChallenge,
      violations: this.violationService.getConfirmedViolations()
    }
  }

  /**
   * Starts a brand new single-player session (20, 50, 100, or custom song count).
   */
  startSession(userConfig = {}, { practiceSongs = null } = {}) {
    this.stopTimer()
    const config = {
      ...DEFAULT_SESSION_CONFIG,
      ...userConfig,
      hintsPerSession: {
        ...DEFAULT_SESSION_CONFIG.hintsPerSession,
        ...(userConfig.hintsPerSession || {})
      },
      challengeBonuses: {
        ...DEFAULT_SESSION_CONFIG.challengeBonuses,
        ...(userConfig.challengeBonuses || {})
      },
      permissions: {
        ...DEFAULT_SESSION_CONFIG.permissions,
        ...(userConfig.permissions || {})
      }
    }

    const questions = this.questionManager.generateSessionQuestions({
      count: practiceSongs ? practiceSongs.length : config.questionCount,
      categoryMode: config.questionCategoryMode,
      songsOverride: practiceSongs,
      hintsEnabled: true
    })

    const registry = new ChallengeRegistry(config.challengeBonuses)
    const scheduler = new ChallengeRoundScheduler(registry)
    const challengeSchedule = practiceSongs
      ? {}
      : scheduler.schedule({
          questions,
          preset: config.challengePreset,
          micAvailable: Boolean(config.permissions.microphoneEnabled),
          cameraAvailable: Boolean(config.permissions.cameraEnabled)
        })

    this.scoringService = new ChallengeScoringService(config.challengeBonuses)
    this.violationService.reset()

    this.session = {
      sessionId: `sess-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
      status: 'playing', // 'challenge_intro' | 'playing' | 'question_feedback' | 'paused' | 'finished'
      config,
      questions,
      challengeSchedule,
      currentIndex: 0,
      quizScore: 0,
      challengeBonusTotal: 0,
      streak: 0,
      bestStreak: 0,
      correctCount: 0,
      incorrectCount: 0,
      unansweredCount: 0,
      hintsRemaining: {
        fiftyFifty: config.hintsPerSession.fiftyFifty,
        lyricsHint: config.hintsPerSession.lyricsHint
      },
      questionRuntime: this.#createQuestionRuntime(questions[0], challengeSchedule[0], config),
      results: [], // per-question records
      isPracticeMode: Boolean(practiceSongs),
      startedAt: new Date().toISOString()
    }

    // If first question is a challenge, show pre-challenge transition
    if (challengeSchedule[0]) {
      this.session.status = 'challenge_intro'
    }

    this.persistenceService.saveSession(this.session)
    this.#emit()
    return this.getState()
  }

  /**
   * Restores a paused or interrupted session from localStorage.
   */
  restoreSession() {
    this.stopTimer()
    const saved = this.persistenceService.loadSession()
    if (!saved) return null

    this.scoringService = new ChallengeScoringService(saved.config?.challengeBonuses || {})
    this.violationService.reset()
    this.session = saved

    // If browser was refreshed mid-question, resume cleanly at current question
    if (this.session.status === 'playing' && this.session.questionRuntime?.locked) {
      this.session.status = 'question_feedback'
    }
    this.#emit()
    return this.getState()
  }

  #createQuestionRuntime(question, challenge, config) {
    const timeLimit = challenge?.timeLimitOverride || config.defaultAnswerTime || 30
    return {
      questionId: question?.questionId,
      timeLimit,
      timeRemaining: timeLimit,
      locked: false,
      selectedAnswer: null,
      eliminatedChoices: [],
      lyricsHintRevealed: false,
      hintsUsedCount: 0,
      responseTime: 0,
      startedAtMs: Date.now(),
      lastOutcome: null
    }
  }

  /**
   * Confirms the Pre-Challenge transition and begins the Special Round.
   */
  startActiveChallenge() {
    if (!this.session || this.session.status !== 'challenge_intro') return
    this.violationService.reset()
    const q = this.session.questions[this.session.currentIndex]
    const ch = this.session.challengeSchedule[this.session.currentIndex]
    this.session.questionRuntime = this.#createQuestionRuntime(q, ch, this.session.config)
    this.session.status = 'playing'
    this.persistenceService.saveSession(this.session)
    this.#emit()
  }

  /**
   * Replaces or skips an incompatible challenge when hardware permission is unavailable.
   */
  handleMissingChallengePermission() {
    if (!this.session) return null
    const idx = this.session.currentIndex
    const currentChallenge = this.session.challengeSchedule[idx]
    if (!currentChallenge) return null

    const registry = new ChallengeRegistry(this.session.config.challengeBonuses)
    const scheduler = new ChallengeRoundScheduler(registry)
    const usedIds = Object.values(this.session.challengeSchedule).map((c) => c.id)
    const q = this.session.questions[idx]

    const replacement = scheduler.pickReplacementChallenge({
      usedChallengeIds: usedIds,
      micAvailable: Boolean(this.session.config.permissions.microphoneEnabled),
      cameraAvailable: Boolean(this.session.config.permissions.cameraEnabled),
      hasInstrumental: Boolean(q?.songSnapshot?.instrumentalUrl)
    })

    if (replacement) {
      this.session.challengeSchedule[idx] = {
        ...replacement,
        questionIndex: idx,
        questionNumber: idx + 1
      }
      this.session.questionRuntime = this.#createQuestionRuntime(
        q,
        this.session.challengeSchedule[idx],
        this.session.config
      )
    } else {
      delete this.session.challengeSchedule[idx]
      this.session.status = 'playing'
      this.session.questionRuntime = this.#createQuestionRuntime(q, null, this.session.config)
    }

    this.persistenceService.saveSession(this.session)
    this.#emit()
    return this.session.challengeSchedule[idx] || null
  }

  /**
   * Starts or resumes the single active countdown timer (prevents duplicate timers).
   */
  startTimer(onTick = null, onTimeout = null) {
    this.stopTimer()
    if (!this.session || this.session.status !== 'playing' || this.session.questionRuntime?.locked) {
      return
    }
    this.session.questionRuntime.startedAtMs = Date.now()

    this.timerInterval = setInterval(() => {
      if (!this.session || this.session.status !== 'playing' || this.session.questionRuntime?.locked) {
        this.stopTimer()
        return
      }
      const next = Math.max(0, this.session.questionRuntime.timeRemaining - 1)
      this.session.questionRuntime.timeRemaining = next
      onTick?.(next)

      if (next <= 0) {
        this.stopTimer()
        const outcome = this.handleTimeout()
        onTimeout?.(outcome)
      } else {
        this.#emit()
      }
    }, 1000)
  }

  stopTimer() {
    if (this.timerInterval) {
      clearInterval(this.timerInterval)
      this.timerInterval = null
    }
  }

  /**
   * Uses the 50:50 hint: removes 2 incorrect choices.
   */
  useFiftyFiftyHint() {
    if (!this.session || this.session.status !== 'playing') return false
    const rt = this.session.questionRuntime
    if (rt.locked || rt.eliminatedChoices.length > 0 || this.session.hintsRemaining.fiftyFifty <= 0) {
      return false
    }

    const q = this.session.questions[this.session.currentIndex]
    const wrongChoices = q.choices.filter((c) => c !== q.correctAnswer)
    const toRemove = wrongChoices.sort(() => Math.random() - 0.5).slice(0, 2)

    rt.eliminatedChoices = toRemove
    rt.hintsUsedCount += 1
    this.session.hintsRemaining.fiftyFifty -= 1
    this.persistenceService.saveSession(this.session)
    this.#emit()
    return true
  }

  /**
   * Uses the Lyrics Hint: reveals the permitted lyric clue.
   */
  useLyricsHint() {
    if (!this.session || this.session.status !== 'playing') return false
    const rt = this.session.questionRuntime
    if (rt.locked || rt.lyricsHintRevealed || this.session.hintsRemaining.lyricsHint <= 0) {
      return false
    }

    rt.lyricsHintRevealed = true
    rt.hintsUsedCount += 1
    this.session.hintsRemaining.lyricsHint -= 1
    this.persistenceService.saveSession(this.session)
    this.#emit()
    return true
  }

  /**
   * Feeds a live detector signal into the ViolationEvaluationService during a Special Round.
   */
  ingestDetectorSignal(signal) {
    if (!this.session || this.session.status !== 'playing' || this.session.questionRuntime?.locked) {
      return null
    }
    const ch = this.session.challengeSchedule[this.session.currentIndex]
    if (!ch) return null

    // Only evaluate rules matching the active challenge
    const allowedRules = ch.id === CHALLENGE_TYPES.HARDCORE
      ? [CHALLENGE_TYPES.NO_SINGING, CHALLENGE_TYPES.NO_DANCING]
      : [ch.id]

    if (!allowedRules.includes(signal?.rule)) return null

    const evaluation = this.violationService.ingestSignal(signal)
    if (evaluation?.violated) {
      this.#emit()
    }
    return evaluation
  }

  /**
   * Submits and locks the player's selected answer (prevents duplicate submissions).
   */
  submitAnswer(choice) {
    if (!this.session || this.session.status !== 'playing') return null
    const rt = this.session.questionRuntime
    if (!rt || rt.locked) return null
    if (rt.eliminatedChoices.includes(choice)) return null

    return this.#finalizeQuestion({
      selectedAnswer: choice,
      timedOut: false
    })
  }

  /**
   * Marks the question as unanswered when countdown hits zero.
   */
  handleTimeout() {
    if (!this.session || this.session.status !== 'playing') return null
    const rt = this.session.questionRuntime
    if (!rt || rt.locked) return null

    return this.#finalizeQuestion({
      selectedAnswer: null,
      timedOut: true
    })
  }

  #finalizeQuestion({ selectedAnswer, timedOut }) {
    this.stopTimer()
    const rt = this.session.questionRuntime
    rt.locked = true
    rt.selectedAnswer = selectedAnswer

    const q = this.session.questions[this.session.currentIndex]
    const ch = this.session.challengeSchedule[this.session.currentIndex] || null
    const elapsed = Math.max(0.5, Number((rt.timeLimit - rt.timeRemaining).toFixed(1)))
    rt.responseTime = timedOut ? rt.timeLimit : elapsed

    const isCorrect = !timedOut && selectedAnswer === q.correctAnswer
    const status = timedOut ? 'unanswered' : isCorrect ? 'correct' : 'incorrect'

    // Update streak
    if (isCorrect) {
      this.session.streak += 1
      this.session.bestStreak = Math.max(this.session.bestStreak, this.session.streak)
      this.session.correctCount += 1
    } else {
      this.session.streak = 0
      if (status === 'incorrect') this.session.incorrectCount += 1
      else this.session.unansweredCount += 1
    }

    // Scoring (Normal Quiz Points vs Special Challenge Bonus kept strictly separate)
    const scoring = this.scoringService.calculateQuestionPoints({
      isCorrect,
      difficultyLevel: q.questionDifficultyLevel,
      timeRemaining: rt.timeRemaining,
      totalTime: rt.timeLimit,
      hintsUsed: rt.hintsUsedCount
    })

    const violated = this.violationService.hasViolated()
    const violations = this.violationService.getConfirmedViolations()
    const challengeOutcome = ch
      ? this.scoringService.calculateChallengeBonus({
          challenge: ch,
          violated,
          answeredCorrectly: isCorrect
        })
      : null

    this.session.quizScore += scoring.totalQuizPoints
    if (challengeOutcome?.awardedBonus) {
      this.session.challengeBonusTotal += challengeOutcome.awardedBonus
    }

    // Update automatic difficulty evaluator (Personal & Global history)
    this.difficultyService.recordOutcome({
      songId: q.songId,
      questionKey: q.questionKey,
      correct: isCorrect,
      responseTime: rt.responseTime,
      hintsUsed: rt.hintsUsedCount,
      selectedChoice: selectedAnswer
    })

    // Update lifetime single-player statistics & song collection
    this.statisticsService.recordQuestionResult({
      song: q.songSnapshot,
      status,
      responseTime: rt.responseTime,
      difficultyLevel: q.questionDifficultyLevel,
      currentStreak: this.session.streak,
      challengeResult: challengeOutcome
        ? { passed: challengeOutcome.passed, bonusAwarded: challengeOutcome.awardedBonus }
        : null
    })

    const resultRecord = {
      questionId: q.questionId,
      questionNumber: q.questionNumber,
      questionType: q.questionType,
      songId: q.songId,
      song: q.songSnapshot,
      prompt: q.prompt,
      choices: q.choices,
      correctAnswer: q.correctAnswer,
      selectedAnswer,
      status,
      responseTime: rt.responseTime,
      hintsUsed: rt.hintsUsedCount,
      difficultyScore: q.questionDifficulty,
      difficultyLevel: q.questionDifficultyLevel,
      points: scoring,
      challenge: ch
        ? {
            id: ch.id,
            name: ch.name,
            icon: ch.icon,
            tier: ch.tier,
            violated,
            violations,
            ...challengeOutcome
          }
        : null
    }

    rt.lastOutcome = resultRecord
    this.session.results.push(resultRecord)
    this.session.status = 'question_feedback'
    this.persistenceService.saveSession(this.session)
    this.#emit()
    return resultRecord
  }

  /**
   * Advances to the next question or finishes the session.
   */
  nextQuestion() {
    if (!this.session) return null
    this.stopTimer()
    const nextIdx = this.session.currentIndex + 1
    if (nextIdx >= this.session.questions.length) {
      return this.finishSession()
    }

    this.session.currentIndex = nextIdx
    this.violationService.reset()
    const nextQ = this.session.questions[nextIdx]
    const nextCh = this.session.challengeSchedule[nextIdx] || null
    this.session.questionRuntime = this.#createQuestionRuntime(nextQ, nextCh, this.session.config)
    this.session.status = nextCh ? 'challenge_intro' : 'playing'
    this.persistenceService.saveSession(this.session)
    this.#emit()
    return this.getState()
  }

  pauseSession() {
    if (!this.session || this.session.status === 'finished') return
    this.stopTimer()
    this.session.pausedFromStatus = this.session.status
    this.session.status = 'paused'
    this.persistenceService.saveSession(this.session)
    this.#emit()
  }

  resumeFromPause() {
    if (!this.session || this.session.status !== 'paused') return
    this.session.status = this.session.pausedFromStatus || 'playing'
    delete this.session.pausedFromStatus
    this.persistenceService.saveSession(this.session)
    this.#emit()
  }

  finishSession() {
    if (!this.session) return null
    this.stopTimer()
    this.session.status = 'finished'
    this.session.finishedAt = new Date().toISOString()

    const summary = this.buildSessionSummary()
    this.session.summary = summary
    this.statisticsService.recordSessionSummary(summary)
    this.persistenceService.clearSession()
    this.#emit()
    return summary
  }

  abandonSession() {
    this.stopTimer()
    this.persistenceService.clearSession()
    this.session = null
    this.#emit()
  }

  buildSessionSummary() {
    if (!this.session) return null
    const results = this.session.results
    const totalQuestions = this.session.questions.length
    const answered = results.filter((r) => r.status !== 'unanswered')
    const avgTime = answered.length > 0
      ? Number((answered.reduce((acc, r) => acc + r.responseTime, 0) / answered.length).toFixed(1))
      : 0
    const accuracy = totalQuestions > 0
      ? Math.round((this.session.correctCount / totalQuestions) * 100)
      : 0

    const challenges = results.filter((r) => r.challenge)
    const challengesPassed = challenges.filter((r) => r.challenge.passed).length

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

    return {
      sessionId: this.session.sessionId,
      totalQuestions,
      quizPoints: this.session.quizScore,
      challengeBonus: this.session.challengeBonusTotal,
      totalScore: this.session.quizScore + this.session.challengeBonusTotal,
      correctCount: this.session.correctCount,
      incorrectCount: this.session.incorrectCount,
      unansweredCount: this.session.unansweredCount,
      accuracy,
      bestStreak: this.session.bestStreak,
      averageResponseTime: avgTime,
      challengesTotal: challenges.length,
      challengesPassed,
      challengeCompletionRate: challenges.length > 0
        ? Math.round((challengesPassed / challenges.length) * 100)
        : 0,
      byDifficulty,
      incorrectQuestions: results.filter((r) => r.status !== 'correct'),
      allResults: results
    }
  }
}
