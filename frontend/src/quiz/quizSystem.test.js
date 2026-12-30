import test from 'node:test'
import assert from 'node:assert/strict'

import { createSafeStorage, CHALLENGE_PRESETS, CHALLENGE_TYPES, DIFFICULTY_LEVELS, MUSICAL_SECTIONS } from './types.js'
import { DifficultyEvaluationService } from './DifficultyEvaluationService.js'
import { SongDatabaseService } from './songDatabase.js'
import { QuestionManager } from './QuestionManager.js'
import { ChallengeRoundScheduler } from './ChallengeRoundScheduler.js'
import { ChallengeScoringService } from './ChallengeScoringService.js'
import { ViolationEvaluationService } from './ViolationEvaluationService.js'
import { QuizEngine } from './QuizEngine.js'

test('DifficultyEvaluationService redistributes weights when history is unavailable and separates Song vs Question difficulty', () => {
  const storage = createSafeStorage()
  const svc = new DifficultyEvaluationService(storage, { minSampleThreshold: 5 })

  const weights = svc.getRedistributedWeights()
  const totalWeight =
    weights.clipDuration +
    weights.musicalSection +
    weights.estimatedFamiliarity +
    weights.choiceSimilarity +
    weights.historicalPerformance

  assert.equal(weights.historicalPerformance, 0)
  assert.ok(Math.abs(totalWeight - 1) < 1e-9)

  const song = {
    id: 'song-test-1',
    familiarity: 90,
    recognizability: 92,
    popularity: 94,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS
  }

  const songDiff = svc.evaluateSongDifficulty(song)
  const easyQ = svc.evaluateQuestionDifficulty({
    song,
    questionKey: 'q-easy',
    clipDuration: 25,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    choiceSimilarity: 20
  })
  const hardQ = svc.evaluateQuestionDifficulty({
    song,
    questionKey: 'q-hard',
    clipDuration: 4,
    musicalSection: MUSICAL_SECTIONS.BRIDGE,
    choiceSimilarity: 88,
    hintsAvailable: false
  })

  assert.equal(songDiff.level, DIFFICULTY_LEVELS.EASY)
  assert.equal(easyQ.level, DIFFICULTY_LEVELS.EASY)
  assert.equal(hardQ.level, DIFFICULTY_LEVELS.HARD)
  assert.ok(hardQ.score > easyQ.score)
})

test('DifficultyEvaluationService updates Personal and Global difficulty separately after sample threshold', () => {
  const storage = createSafeStorage()
  const svc = new DifficultyEvaluationService(storage, { minSampleThreshold: 5 })
  const song = { id: 'song-dyn', familiarity: 80, recognizability: 80, popularity: 80 }

  // Record 2 personal misses only (should personalize personal difficulty without crossing global threshold 5)
  svc.recordOutcome({ songId: 'song-dyn', questionKey: 'qk1', correct: false, responseTime: 26, hintsUsed: 1, scope: 'personal' })
  svc.recordOutcome({ songId: 'song-dyn', questionKey: 'qk1', correct: false, responseTime: 28, hintsUsed: 1, scope: 'personal' })

  const evalMid = svc.evaluateQuestionDifficulty({
    song,
    questionKey: 'qk1',
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS
  })

  assert.equal(evalMid.globalDifficulty.isDynamic, false)
  assert.equal(evalMid.personalDifficulty.isPersonalized, true)
  assert.ok(evalMid.personalDifficulty.score > evalMid.globalDifficulty.score)

  // Now add 5 global misses
  for (let i = 0; i < 5; i++) {
    svc.recordOutcome({ songId: 'song-dyn', questionKey: 'qk1', correct: false, responseTime: 25, hintsUsed: 1, scope: 'global' })
  }

  const evalAfter = svc.evaluateQuestionDifficulty({
    song,
    questionKey: 'qk1',
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS
  })
  assert.equal(evalAfter.globalDifficulty.isDynamic, true)
  assert.equal(evalAfter.globalDifficulty.sampleCount, 5)
})

test('QuestionManager supports 20, 50, 100 and custom counts without a 15-question limit', () => {
  const storage = createSafeStorage()
  const diff = new DifficultyEvaluationService(storage)
  const db = new SongDatabaseService(storage, diff)
  const qm = new QuestionManager(db, diff)

  for (const count of [20, 50, 100, 37]) {
    const qs = qm.generateSessionQuestions({ count })
    assert.equal(qs.length, count)
    for (const q of qs) {
      assert.equal(q.choices.length, 4)
      assert.ok(q.choices.includes(q.correctAnswer))
    }
  }
})

test('ChallengeRoundScheduler matches 20->2, 50->5, 100->10 default counts, excludes unpermitted sensors, and avoids repeats', () => {
  const storage = createSafeStorage()
  const diff = new DifficultyEvaluationService(storage)
  const db = new SongDatabaseService(storage, diff)
  const qm = new QuestionManager(db, diff)
  const scheduler = new ChallengeRoundScheduler()

  const q20 = qm.generateSessionQuestions({ count: 20 })
  const q50 = qm.generateSessionQuestions({ count: 50 })
  const q100 = qm.generateSessionQuestions({ count: 100 })

  const s20 = scheduler.schedule({ questions: q20, preset: CHALLENGE_PRESETS.NORMAL, micAvailable: true, cameraAvailable: true })
  const s50 = scheduler.schedule({ questions: q50, preset: CHALLENGE_PRESETS.NORMAL, micAvailable: true, cameraAvailable: true })
  const s100 = scheduler.schedule({ questions: q100, preset: CHALLENGE_PRESETS.NORMAL, micAvailable: false, cameraAvailable: false })

  assert.equal(Object.keys(s20).length, 2)
  assert.equal(Object.keys(s50).length, 5)
  assert.equal(Object.keys(s100).length, 10)

  // Verify no duplicates when <= pool size
  const ids50 = Object.values(s50).map((c) => c.id)
  assert.equal(new Set(ids50).size, ids50.length)

  // Verify hardware challenges excluded when mic & camera are disabled
  for (const ch of Object.values(s100)) {
    assert.equal(ch.requiresMic, false)
    assert.equal(ch.requiresCamera, false)
  }
})

test('ChallengeScoringService preserves music quiz points when a challenge violation forfeits only the bonus', () => {
  const scoring = new ChallengeScoringService()
  const musicPts = scoring.calculateQuestionPoints({
    isCorrect: true,
    difficultyLevel: DIFFICULTY_LEVELS.HARD,
    timeRemaining: 20,
    totalTime: 30,
    hintsUsed: 0
  })

  assert.ok(musicPts.totalQuizPoints >= 200)

  const violatedBonus = scoring.calculateChallengeBonus({
    challenge: { id: CHALLENGE_TYPES.NO_SINGING, tier: 'DIFFICULT', bonusPoints: 100 },
    violated: true,
    answeredCorrectly: true
  })

  assert.equal(violatedBonus.awardedBonus, 0)
  assert.equal(violatedBonus.passed, false)
  // Music recognition points remain untouched
  assert.ok(musicPts.totalQuizPoints > 200)
})

test('ViolationEvaluationService ignores isolated spikes and requires sustained high-confidence duration', () => {
  const evaluator = new ViolationEvaluationService({ singingConfidence: 0.72, singingDurationMs: 1500 })

  // Low confidence ignored
  const low = evaluator.ingestSignal({ rule: 'NO_SINGING', confidence: 0.5, timestamp: 1000 })
  assert.equal(low.violated, false)

  // Single high-confidence spike (not sustained)
  const spike = evaluator.ingestSignal({ rule: 'NO_SINGING', confidence: 0.9, timestamp: 2000 })
  assert.equal(spike.violated, false)
  assert.equal(evaluator.hasViolated(), false)

  // Sustained high confidence >= 1500ms across regular polling intervals
  evaluator.ingestSignal({ rule: 'NO_SINGING', confidence: 0.85, timestamp: 2450 })
  evaluator.ingestSignal({ rule: 'NO_SINGING', confidence: 0.86, timestamp: 2900 })
  evaluator.ingestSignal({ rule: 'NO_SINGING', confidence: 0.87, timestamp: 3350 })
  const confirmed = evaluator.ingestSignal({ rule: 'NO_SINGING', confidence: 0.88, timestamp: 3650 })
  assert.equal(confirmed.violated, true)
  assert.equal(evaluator.hasViolated(), true)
  assert.equal(evaluator.getConfirmedViolations().length, 1)
})

test('QuizEngine locks duplicate answers, handles 50:50 hints, and persists/restores sessions', () => {
  const storage = createSafeStorage()
  const engine = new QuizEngine({ storage })

  const state = engine.startSession({
    questionCount: 20,
    challengePreset: CHALLENGE_PRESETS.OFF
  })

  assert.equal(state.questions.length, 20)
  assert.equal(state.status, 'playing')

  // Use 50:50 hint
  const used = engine.useFiftyFiftyHint()
  assert.equal(used, true)
  assert.equal(engine.getState().questionRuntime.eliminatedChoices.length, 2)
  assert.equal(engine.getState().hintsRemaining.fiftyFifty, 2)

  // Submit correct answer
  const q1 = engine.getState().currentQuestion
  const res1 = engine.submitAnswer(q1.correctAnswer)
  assert.equal(res1.status, 'correct')

  // Duplicate submission must be blocked
  const dup = engine.submitAnswer(q1.correctAnswer)
  assert.equal(dup, null)

  // Advance to Q2 and pause
  engine.nextQuestion()
  engine.pauseSession()
  assert.equal(engine.getState().status, 'paused')

  // Simulate browser refresh by creating a fresh QuizEngine with the same storage
  const restoredEngine = new QuizEngine({ storage })
  const restored = restoredEngine.restoreSession()
  assert.ok(restored)
  assert.equal(restored.currentIndex, 1)
  assert.equal(restored.correctCount, 1)
  assert.ok(restored.quizScore > 0)
})
