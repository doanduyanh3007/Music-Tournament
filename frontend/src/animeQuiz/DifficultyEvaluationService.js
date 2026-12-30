import { DIFFICULTY_LEVELS, MUSICAL_SECTIONS, STORAGE_KEYS } from './types.js'
import { readVersionedData, writeVersionedData } from './storageSchema.js'

export const INITIAL_WEIGHTS = Object.freeze({
  clipDuration: 0.25,
  musicalSection: 0.20,
  songFamiliarity: 0.20,
  choiceSimilarity: 0.20,
  historicalPerformance: 0.15
})

export const MIN_SAMPLE_THRESHOLD = 5

const SECTION_DIFFICULTY = Object.freeze({
  [MUSICAL_SECTIONS.CHORUS]: 20,
  [MUSICAL_SECTIONS.PRE_CHORUS]: 42,
  [MUSICAL_SECTIONS.VERSE]: 55,
  [MUSICAL_SECTIONS.INTRO]: 62,
  [MUSICAL_SECTIONS.OUTRO]: 70,
  [MUSICAL_SECTIONS.BRIDGE]: 78,
  [MUSICAL_SECTIONS.INSTRUMENTAL_BREAK]: 88
})

function emptyHistory() {
  return {
    globalSongs: {},
    globalQuestions: {},
    personalSongs: {},
    personalQuestions: {}
  }
}

/**
 * Automatic Difficulty Evaluation Service.
 * - Keeps Song Difficulty and Question Difficulty independent.
 * - Keeps Global Difficulty and Personal Difficulty strictly separate.
 * - Redistributes historical weight proportionally when historical data is unavailable.
 * - Marks metadata-defaulted calculations as estimated; never claims AI/audio analysis.
 */
export class DifficultyEvaluationService {
  constructor(storage = null, { minSampleThreshold = MIN_SAMPLE_THRESHOLD } = {}) {
    this.storage = storage
    this.minSampleThreshold = minSampleThreshold
    this.history = this.#load()
  }

  #load() {
    const loaded = readVersionedData(this.storage, STORAGE_KEYS.DIFFICULTY, {
      defaultValue: emptyHistory()
    })
    return {
      globalSongs: loaded?.globalSongs || {},
      globalQuestions: loaded?.globalQuestions || {},
      personalSongs: loaded?.personalSongs || {},
      personalQuestions: loaded?.personalQuestions || {}
    }
  }

  #save() {
    writeVersionedData(this.storage, STORAGE_KEYS.DIFFICULTY, this.history)
  }

  /**
   * Easy: 0-34, Normal: 35-69, Hard: 70-100.
   */
  classifyScore(score) {
    const s = clamp(Math.round(score), 0, 100)
    if (s <= 34) return DIFFICULTY_LEVELS.EASY
    if (s <= 69) return DIFFICULTY_LEVELS.NORMAL
    return DIFFICULTY_LEVELS.HARD
  }

  /**
   * Normalizes clip duration (4s or less -> 95 hard, 25s+ -> 15 easy).
   */
  normalizeClipDuration(durationSec) {
    const d = clamp(Number(durationSec) || 20, 2, 60)
    if (d >= 25) return 15
    if (d <= 4) return 95
    return clamp(((25 - d) / (25 - 4)) * (95 - 15) + 15, 0, 100)
  }

  normalizeMusicalSection(section) {
    return SECTION_DIFFICULTY[section] ?? 50
  }

  /**
   * Normalizes song familiarity into difficulty (high familiarity => low difficulty).
   * Returns { value, isEstimated }.
   */
  normalizeFamiliarity(song) {
    const hasFam = song?.familiarity !== null && song?.familiarity !== undefined
    const hasRec = song?.recognizability !== null && song?.recognizability !== undefined
    const fam = hasFam ? clamp(Number(song.familiarity), 0, 100) : 50
    const rec = hasRec ? clamp(Number(song.recognizability), 0, 100) : fam
    const combined = fam * 0.6 + rec * 0.4
    return {
      value: clamp(100 - combined, 0, 100),
      isEstimated: !hasFam || !hasRec
    }
  }

  normalizeChoiceSimilarity(similarity) {
    return clamp(Number(similarity ?? 40), 0, 100)
  }

  getRedistributedWeights() {
    const baseSum =
      INITIAL_WEIGHTS.clipDuration +
      INITIAL_WEIGHTS.musicalSection +
      INITIAL_WEIGHTS.songFamiliarity +
      INITIAL_WEIGHTS.choiceSimilarity

    return {
      clipDuration: INITIAL_WEIGHTS.clipDuration / baseSum,
      musicalSection: INITIAL_WEIGHTS.musicalSection / baseSum,
      songFamiliarity: INITIAL_WEIGHTS.songFamiliarity / baseSum,
      choiceSimilarity: INITIAL_WEIGHTS.choiceSimilarity / baseSum,
      historicalPerformance: 0
    }
  }

  computeHistoricalScore(record, threshold = this.minSampleThreshold) {
    if (!record || record.attempts < threshold) return null
    const accuracy = record.correct / record.attempts
    const avgTime = record.totalResponseTime / record.attempts
    const hintRate = record.hintsUsed / record.attempts

    const missComponent = (1 - accuracy) * 100
    const timeComponent = clamp((avgTime / 30) * 100, 0, 100)
    const hintComponent = clamp(hintRate * 100, 0, 100)
    const choiceEntries = Object.values(record.choiceCounts || {})
    const concentration = choiceEntries.length > 0 && record.attempts > 0
      ? clamp((Math.max(...choiceEntries) / record.attempts) * 100, 0, 100)
      : 35

    return clamp(
      missComponent * 0.55 + timeComponent * 0.20 + hintComponent * 0.15 + concentration * 0.10,
      0,
      100
    )
  }

  /**
   * Independent Song Difficulty: general familiarity & recognition difficulty of the song.
   */
  evaluateSongDifficulty(song) {
    const hasFam = song?.familiarity !== null && song?.familiarity !== undefined
    const hasRec = song?.recognizability !== null && song?.recognizability !== undefined
    const hasPop = song?.popularity !== null && song?.popularity !== undefined

    const fam = hasFam ? clamp(Number(song.familiarity), 0, 100) : 50
    const rec = hasRec ? clamp(Number(song.recognizability), 0, 100) : fam
    const pop = hasPop ? clamp(Number(song.popularity), 0, 100) : fam

    const intrinsic = 100 - (fam * 0.4 + rec * 0.35 + pop * 0.25)
    const globalHist = song?.id ? this.computeHistoricalScore(this.history.globalSongs[song.id]) : null

    const score = clamp(
      Math.round(globalHist !== null ? intrinsic * 0.75 + globalHist * 0.25 : intrinsic),
      0,
      100
    )

    return {
      score,
      level: this.classifyScore(score),
      isEstimated: !hasFam || !hasRec || !hasPop,
      hasGlobalHistory: globalHist !== null
    }
  }

  /**
   * Independent Question Difficulty: evaluates the specific question & clip configuration.
   * Returns separate Global Difficulty and Personal Difficulty objects.
   */
  evaluateQuestionDifficulty({
    song,
    questionKey,
    clipDuration,
    musicalSection,
    choiceSimilarity = 40
  }) {
    const durationFactor = this.normalizeClipDuration(clipDuration ?? song?.clipDuration)
    const sectionFactor = this.normalizeMusicalSection(musicalSection ?? song?.musicalSection)
    const famNorm = this.normalizeFamiliarity(song)
    const similarityFactor = this.normalizeChoiceSimilarity(choiceSimilarity)

    const qKey = questionKey || `${song?.id || 'song'}:${musicalSection || song?.musicalSection}:${clipDuration ?? song?.clipDuration}`
    const globalRec = this.history.globalQuestions[qKey]
    const personalRec = this.history.personalQuestions[qKey] || this.history.personalSongs[song?.id]

    const globalHist = this.computeHistoricalScore(globalRec)
    const personalHist = this.computeHistoricalScore(personalRec, 2)

    const globalScore = this.#combine({
      durationFactor,
      sectionFactor,
      familiarityFactor: famNorm.value,
      similarityFactor,
      historicalFactor: globalHist
    })

    const personalScore = personalHist !== null
      ? this.#combine({
          durationFactor,
          sectionFactor,
          familiarityFactor: famNorm.value,
          similarityFactor,
          historicalFactor: personalHist
        })
      : globalScore

    return {
      score: globalScore,
      level: this.classifyScore(globalScore),
      isEstimated: famNorm.isEstimated || !song?.musicalSection,
      weightsUsed: globalHist !== null ? { ...INITIAL_WEIGHTS } : this.getRedistributedWeights(),
      globalDifficulty: {
        score: globalScore,
        level: this.classifyScore(globalScore),
        sampleCount: globalRec?.attempts || 0,
        hasHistory: globalHist !== null
      },
      personalDifficulty: {
        score: personalScore,
        level: this.classifyScore(personalScore),
        sampleCount: personalRec?.attempts || 0,
        isPersonalized: personalHist !== null
      },
      factors: {
        clipDuration: Math.round(durationFactor),
        musicalSection: Math.round(sectionFactor),
        songFamiliarity: Math.round(famNorm.value),
        choiceSimilarity: Math.round(similarityFactor),
        historicalPerformance: globalHist !== null ? Math.round(globalHist) : null
      }
    }
  }

  #combine({ durationFactor, sectionFactor, familiarityFactor, similarityFactor, historicalFactor }) {
    const weights = historicalFactor !== null ? INITIAL_WEIGHTS : this.getRedistributedWeights()
    const combined =
      durationFactor * weights.clipDuration +
      sectionFactor * weights.musicalSection +
      familiarityFactor * weights.songFamiliarity +
      similarityFactor * weights.choiceSimilarity +
      (historicalFactor !== null ? historicalFactor * weights.historicalPerformance : 0)

    return clamp(Math.round(combined), 0, 100)
  }

  /**
   * Updates historical outcomes. Global and Personal buckets remain completely distinct.
   */
  recordOutcome({
    songId,
    questionKey,
    correct,
    responseTime,
    hintsUsed = 0,
    selectedChoice = null,
    scope = 'personal' // 'personal' | 'global' | 'both'
  }) {
    const updateBucket = (bucket, key) => {
      if (!key) return
      const prev = bucket[key] || {
        attempts: 0,
        correct: 0,
        totalResponseTime: 0,
        hintsUsed: 0,
        choiceCounts: {}
      }
      prev.attempts += 1
      if (correct) prev.correct += 1
      prev.totalResponseTime += Math.max(0, Number(responseTime) || 0)
      prev.hintsUsed += Math.max(0, Number(hintsUsed) || 0)
      if (selectedChoice) {
        prev.choiceCounts[selectedChoice] = (prev.choiceCounts[selectedChoice] || 0) + 1
      }
      bucket[key] = prev
    }

    if (scope === 'personal' || scope === 'both') {
      updateBucket(this.history.personalSongs, songId)
      updateBucket(this.history.personalQuestions, questionKey)
    }

    if (scope === 'global' || scope === 'both') {
      updateBucket(this.history.globalSongs, songId)
      updateBucket(this.history.globalQuestions, questionKey)
    }

    this.#save()
  }

  getHistorySnapshot() {
    return JSON.parse(JSON.stringify(this.history))
  }
}

function clamp(v, min, max) {
  return Math.max(min, Math.min(max, v))
}
