import { DIFFICULTY_LEVELS, MUSICAL_SECTIONS, createSafeStorage } from './types.js'

const STATS_STORAGE_KEY = 'animeMusicQuiz.difficultyStats.v1'

export const INITIAL_WEIGHTS = Object.freeze({
  clipDuration: 0.25,
  musicalSection: 0.20,
  estimatedFamiliarity: 0.20,
  choiceSimilarity: 0.20,
  historicalPerformance: 0.15
})

export const MIN_SAMPLE_THRESHOLD = 5

const SECTION_DIFFICULTY_SCORE = Object.freeze({
  [MUSICAL_SECTIONS.CHORUS]: 20,
  [MUSICAL_SECTIONS.PRE_CHORUS]: 42,
  [MUSICAL_SECTIONS.VERSE]: 55,
  [MUSICAL_SECTIONS.INTRO]: 62,
  [MUSICAL_SECTIONS.OUTRO]: 70,
  [MUSICAL_SECTIONS.BRIDGE]: 78,
  [MUSICAL_SECTIONS.INSTRUMENTAL_BREAK]: 88
})

/**
 * Automatic Difficulty Evaluation Service.
 *
 * Maintains independent Song Difficulty vs. Question Difficulty,
 * and separates Global aggregated performance from Personal player history.
 * Does not claim AI audio analysis.
 */
export class DifficultyEvaluationService {
  constructor(storage = null, { minSampleThreshold = MIN_SAMPLE_THRESHOLD } = {}) {
    this.storage = createSafeStorage(storage)
    this.minSampleThreshold = minSampleThreshold
    this.history = this.#loadHistory()
  }

  #loadHistory() {
    try {
      const raw = this.storage.getItem(STATS_STORAGE_KEY)
      if (raw) {
        const parsed = JSON.parse(raw)
        return {
          globalSongs: parsed.globalSongs || {},
          globalQuestions: parsed.globalQuestions || {},
          personalSongs: parsed.personalSongs || {},
          personalQuestions: parsed.personalQuestions || {}
        }
      }
    } catch {
      // Ignore parse error
    }
    return {
      globalSongs: {},
      globalQuestions: {},
      personalSongs: {},
      personalQuestions: {}
    }
  }

  #saveHistory() {
    try {
      this.storage.setItem(STATS_STORAGE_KEY, JSON.stringify(this.history))
    } catch {
      // Ignore storage error
    }
  }

  /**
   * Maps numeric 0-100 difficulty score to Easy / Normal / Hard.
   * Easy: 0-34, Normal: 35-69, Hard: 70-100.
   */
  classifyScore(score) {
    const clamped = clamp(Math.round(score), 0, 100)
    if (clamped <= 34) return DIFFICULTY_LEVELS.EASY
    if (clamped <= 69) return DIFFICULTY_LEVELS.NORMAL
    return DIFFICULTY_LEVELS.HARD
  }

  /**
   * Normalizes clip duration (3s -> 100 hard, 25s+ -> 15 easy).
   */
  normalizeClipDuration(durationSeconds) {
    const duration = Math.max(2, Math.min(45, Number(durationSeconds) || 20))
    if (duration >= 25) return 15
    if (duration <= 4) return 96
    // Linear interpolation between 4s (96) and 25s (15)
    return clamp(((25 - duration) / (25 - 4)) * (96 - 15) + 15, 0, 100)
  }

  /**
   * Normalizes musical section into 0-100 difficulty.
   */
  normalizeMusicalSection(section) {
    return SECTION_DIFFICULTY_SCORE[section] ?? 50
  }

  /**
   * Normalizes song familiarity (higher familiarity = lower difficulty).
   */
  normalizeFamiliarity(song) {
    const fam = clamp(Number(song?.familiarity ?? 70), 0, 100)
    const rec = clamp(Number(song?.recognizability ?? fam), 0, 100)
    const combined = fam * 0.6 + rec * 0.4
    return clamp(100 - combined, 0, 100)
  }

  /**
   * Normalizes similarity between the correct song and incorrect choices (0-100).
   */
  normalizeChoiceSimilarity(similarityScore) {
    return clamp(Number(similarityScore ?? 40), 0, 100)
  }

  /**
   * Computes a 0-100 difficulty signal from recorded gameplay stats.
   * Returns null if sample count is below threshold.
   */
  computeHistoricalDifficulty(record, threshold = this.minSampleThreshold) {
    if (!record || record.attempts < threshold) return null

    const accuracy = record.correct / record.attempts
    const avgTime = record.totalResponseTime / record.attempts
    const hintRate = record.hintsUsed / record.attempts

    // Wrong rate drives difficulty up; slow response & hint usage add to difficulty;
    // concentrated wrong-choice distribution (high distractor confusion) raises it slightly.
    const missScore = (1 - accuracy) * 100
    const timeScore = clamp((avgTime / 30) * 100, 0, 100)
    const hintScore = clamp(hintRate * 100, 0, 100)
    const distractorEntropyScore = this.#computeDistractorConcentration(record.choiceCounts, record.attempts)

    return clamp(
      missScore * 0.55 + timeScore * 0.20 + hintScore * 0.15 + distractorEntropyScore * 0.10,
      0,
      100
    )
  }

  #computeDistractorConcentration(choiceCounts = {}, attempts = 1) {
    const entries = Object.values(choiceCounts || {})
    if (entries.length === 0 || attempts <= 0) return 35
    const maxCount = Math.max(...entries)
    return clamp((maxCount / attempts) * 100, 0, 100)
  }

  /**
   * Evaluates Song Difficulty independently from any specific question configuration.
   * Uses familiarity, recognizability, catalogue popularity, and optionally global song stats.
   */
  evaluateSongDifficulty(song) {
    const fam = clamp(Number(song?.familiarity ?? 70), 0, 100)
    const rec = clamp(Number(song?.recognizability ?? fam), 0, 100)
    const pop = clamp(Number(song?.popularity ?? fam), 0, 100)

    const intrinsicScore = 100 - (fam * 0.4 + rec * 0.35 + pop * 0.25)
    const globalRecord = song?.id ? this.history.globalSongs[song.id] : null
    const globalHistorical = this.computeHistoricalDifficulty(globalRecord)

    const finalScore = globalHistorical !== null
      ? Math.round(intrinsicScore * 0.75 + globalHistorical * 0.25)
      : Math.round(intrinsicScore)

    const score = clamp(finalScore, 0, 100)
    return {
      score,
      level: this.classifyScore(score),
      hasGlobalAdjustment: globalHistorical !== null,
      factors: {
        familiarity: fam,
        recognizability: rec,
        popularity: pop,
        globalHistorical
      }
    }
  }

  /**
   * Evaluates Question Difficulty using the 5 weighted factors:
   * - Audio clip duration: 25%
   * - Musical section: 20%
   * - Estimated song familiarity: 20%
   * - Similarity between incorrect choices: 20%
   * - Historical gameplay performance: 15% (redistributed when unavailable)
   *
   * Returns separate Global and Personal difficulty assessments.
   */
  evaluateQuestionDifficulty({
    song,
    questionKey,
    clipDuration,
    musicalSection,
    choiceSimilarity = 40,
    hintsAvailable = true
  }) {
    const durationFactor = this.normalizeClipDuration(clipDuration ?? song?.clipDuration)
    const sectionFactor = this.normalizeMusicalSection(musicalSection ?? song?.musicalSection)
    const familiarityFactor = this.normalizeFamiliarity(song)
    const similarityFactor = this.normalizeChoiceSimilarity(choiceSimilarity)

    const qKey = questionKey || `${song?.id || 'unknown'}:${musicalSection || song?.musicalSection}:${clipDuration || song?.clipDuration}`
    const globalRecord = this.history.globalQuestions[qKey]
    const personalRecord = this.history.personalQuestions[qKey] || this.history.personalSongs[song?.id]

    const globalHist = this.computeHistoricalDifficulty(globalRecord)
    const personalHist = this.computeHistoricalDifficulty(personalRecord, 2)

    const globalScore = this.#combineWeightedFactors({
      durationFactor,
      sectionFactor,
      familiarityFactor,
      similarityFactor,
      historicalFactor: globalHist,
      hintsAvailable
    })

    const personalScore = personalHist !== null
      ? this.#combineWeightedFactors({
          durationFactor,
          sectionFactor,
          familiarityFactor,
          similarityFactor,
          historicalFactor: personalHist,
          hintsAvailable
        })
      : globalScore

    return {
      score: globalScore,
      level: this.classifyScore(globalScore),
      globalDifficulty: {
        score: globalScore,
        level: this.classifyScore(globalScore),
        sampleCount: globalRecord?.attempts || 0,
        isDynamic: globalHist !== null
      },
      personalDifficulty: {
        score: personalScore,
        level: this.classifyScore(personalScore),
        sampleCount: personalRecord?.attempts || 0,
        isPersonalized: personalHist !== null
      },
      weightsUsed: globalHist !== null
        ? { ...INITIAL_WEIGHTS }
        : this.getRedistributedWeights(),
      factors: {
        clipDuration: Math.round(durationFactor),
        musicalSection: Math.round(sectionFactor),
        estimatedFamiliarity: Math.round(familiarityFactor),
        choiceSimilarity: Math.round(similarityFactor),
        historicalPerformance: globalHist !== null ? Math.round(globalHist) : null
      }
    }
  }

  /**
   * Returns weights when historical performance is unavailable:
   * redistributes the 15% historical weight proportionally across the 4 initial factors.
   */
  getRedistributedWeights() {
    const baseSum =
      INITIAL_WEIGHTS.clipDuration +
      INITIAL_WEIGHTS.musicalSection +
      INITIAL_WEIGHTS.estimatedFamiliarity +
      INITIAL_WEIGHTS.choiceSimilarity

    return {
      clipDuration: INITIAL_WEIGHTS.clipDuration / baseSum,
      musicalSection: INITIAL_WEIGHTS.musicalSection / baseSum,
      estimatedFamiliarity: INITIAL_WEIGHTS.estimatedFamiliarity / baseSum,
      choiceSimilarity: INITIAL_WEIGHTS.choiceSimilarity / baseSum,
      historicalPerformance: 0
    }
  }

  #combineWeightedFactors({
    durationFactor,
    sectionFactor,
    familiarityFactor,
    similarityFactor,
    historicalFactor,
    hintsAvailable
  }) {
    const weights = historicalFactor !== null
      ? INITIAL_WEIGHTS
      : this.getRedistributedWeights()

    let combined =
      durationFactor * weights.clipDuration +
      sectionFactor * weights.musicalSection +
      familiarityFactor * weights.estimatedFamiliarity +
      similarityFactor * weights.choiceSimilarity +
      (historicalFactor !== null ? historicalFactor * weights.historicalPerformance : 0)

    // Disabling hints slightly raises question difficulty
    if (!hintsAvailable) {
      combined += 5
    }

    return clamp(Math.round(combined), 0, 100)
  }

  /**
   * Records a gameplay outcome.
   * Updates Personal stats immediately and updates Global stats separately
   * (supporting optional external/aggregated global counts without mixing them).
   */
  recordOutcome({
    songId,
    questionKey,
    correct,
    responseTime,
    hintsUsed = 0,
    selectedChoice = null,
    scope = 'both' // 'personal' | 'global' | 'both'
  }) {
    const updateBucket = (bucket, key) => {
      if (!key) return
      const current = bucket[key] || {
        attempts: 0,
        correct: 0,
        totalResponseTime: 0,
        hintsUsed: 0,
        choiceCounts: {}
      }
      current.attempts += 1
      if (correct) current.correct += 1
      current.totalResponseTime += Math.max(0, Number(responseTime) || 0)
      current.hintsUsed += Math.max(0, Number(hintsUsed) || 0)
      if (selectedChoice) {
        current.choiceCounts[selectedChoice] = (current.choiceCounts[selectedChoice] || 0) + 1
      }
      bucket[key] = current
    }

    if (scope === 'personal' || scope === 'both') {
      updateBucket(this.history.personalSongs, songId)
      updateBucket(this.history.personalQuestions, questionKey)
    }

    if (scope === 'global' || scope === 'both') {
      updateBucket(this.history.globalSongs, songId)
      updateBucket(this.history.globalQuestions, questionKey)
    }

    this.#saveHistory()
  }

  getHistorySnapshot() {
    return JSON.parse(JSON.stringify(this.history))
  }

  resetPersonalHistory() {
    this.history.personalSongs = {}
    this.history.personalQuestions = {}
    this.#saveHistory()
  }
}

function clamp(v, min, max) {
  return Math.max(min, Math.min(max, v))
}
