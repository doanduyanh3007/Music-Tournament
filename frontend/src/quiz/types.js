/**
 * Shared constants, enums, and default configuration for the Anime Music Quiz engine.
 */

export const QUESTION_TYPES = Object.freeze({
  SONG: 'SONG',
  ANIME: 'ANIME',
  ARTIST: 'ARTIST',
  CATEGORY: 'CATEGORY'
})

export const QUESTION_TYPE_LABELS = Object.freeze({
  [QUESTION_TYPES.SONG]: 'Song Quiz',
  [QUESTION_TYPES.ANIME]: 'Anime Quiz',
  [QUESTION_TYPES.ARTIST]: 'Artist Quiz',
  [QUESTION_TYPES.CATEGORY]: 'OP / ED / Insert Quiz'
})

export const MUSICAL_SECTIONS = Object.freeze({
  CHORUS: 'CHORUS',
  PRE_CHORUS: 'PRE_CHORUS',
  VERSE: 'VERSE',
  INTRO: 'INTRO',
  OUTRO: 'OUTRO',
  BRIDGE: 'BRIDGE',
  INSTRUMENTAL_BREAK: 'INSTRUMENTAL_BREAK'
})

export const MUSICAL_SECTION_LABELS = Object.freeze({
  [MUSICAL_SECTIONS.CHORUS]: 'Chorus',
  [MUSICAL_SECTIONS.PRE_CHORUS]: 'Pre-Chorus',
  [MUSICAL_SECTIONS.VERSE]: 'Verse',
  [MUSICAL_SECTIONS.INTRO]: 'Intro',
  [MUSICAL_SECTIONS.OUTRO]: 'Outro',
  [MUSICAL_SECTIONS.BRIDGE]: 'Bridge',
  [MUSICAL_SECTIONS.INSTRUMENTAL_BREAK]: 'Instrumental Break'
})

export const DIFFICULTY_LEVELS = Object.freeze({
  EASY: 'Easy',
  NORMAL: 'Normal',
  HARD: 'Hard'
})

export const BASE_POINTS_BY_DIFFICULTY = Object.freeze({
  [DIFFICULTY_LEVELS.EASY]: 100,
  [DIFFICULTY_LEVELS.NORMAL]: 150,
  [DIFFICULTY_LEVELS.HARD]: 200
})

export const CHALLENGE_TYPES = Object.freeze({
  NO_SINGING: 'NO_SINGING',
  NO_DANCING: 'NO_DANCING',
  POKER_FACE: 'POKER_FACE',
  STILL_MODE: 'STILL_MODE',
  BLIND_GUESS: 'BLIND_GUESS',
  SPEED_CHALLENGE: 'SPEED_CHALLENGE',
  INSTRUMENT_ONLY: 'INSTRUMENT_ONLY',
  SHORT_MEMORY: 'SHORT_MEMORY',
  HARDCORE: 'HARDCORE'
})

export const CHALLENGE_PRESETS = Object.freeze({
  OFF: 'off',
  LIGHT: 'light',
  NORMAL: 'normal',
  CHAOS: 'chaos'
})

export const DEFAULT_CHALLENGE_BONUSES = Object.freeze({
  NORMAL: 50,
  DIFFICULT: 100,
  HARDCORE: 150
})

export const DEFAULT_SESSION_CONFIG = Object.freeze({
  questionCount: 20,
  defaultAnswerTime: 30,
  questionCategoryMode: 'MIXED', // 'SONG' | 'ANIME' | 'ARTIST' | 'CATEGORY' | 'MIXED'
  challengePreset: CHALLENGE_PRESETS.NORMAL,
  hintsPerSession: {
    fiftyFifty: 3,
    lyricsHint: 3
  },
  challengeBonuses: { ...DEFAULT_CHALLENGE_BONUSES },
  permissions: {
    microphoneEnabled: false,
    cameraEnabled: false
  }
})

/**
 * Safe storage helper supporting browser localStorage and Node test fallback.
 */
export function createSafeStorage(storage = null) {
  if (storage) return storage
  try {
    if (typeof globalThis !== 'undefined' && globalThis.localStorage) {
      return globalThis.localStorage
    }
  } catch {
    // Ignore storage access restrictions
  }
  const memory = new Map()
  return {
    getItem: (k) => (memory.has(k) ? memory.get(k) : null),
    setItem: (k, v) => { memory.set(k, String(v)) },
    removeItem: (k) => { memory.delete(k) }
  }
}
