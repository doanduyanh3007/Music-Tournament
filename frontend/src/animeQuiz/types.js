/**
 * Shared constants for the isolated Anime Music Quiz MVP.
 */

export const STORAGE_KEYS = Object.freeze({
  SETTINGS: 'animeMusicQuiz.v1.settings',
  SONGS: 'animeMusicQuiz.v1.songs',
  DIFFICULTY: 'animeMusicQuiz.v1.difficulty',
  STATS: 'animeMusicQuiz.v1.stats',
  ACTIVE_SESSION: 'animeMusicQuiz.v1.activeSession',
  ANALYSIS: 'animeMusicQuiz.v1.analysis'
})

export const VIDEO_SOURCE_TYPES = Object.freeze({
  YOUTUBE: 'youtube',
  MP4: 'mp4'
})

export const MEDIA_STATUS = Object.freeze({
  VERIFIED_YOUTUBE: 'verified_youtube',
  VERIFIED_MP4: 'verified_mp4',
  AUDIO_PREVIEW_ONLY: 'audio_preview_only',
  NEEDS_MEDIA_CONFIG: 'needs_media_config',
  UNAVAILABLE: 'unavailable'
})

export const RECORD_ORIGINS = Object.freeze({
  USER: 'user',
  IMPORTED_QUIZ: 'imported_quiz',
  IMPORTED_TOURNAMENT: 'imported_tournament',
  SEARCH: 'search',
  DEMO: 'demo'
})

export const PLAYER_STATES = Object.freeze({
  IDLE: 'idle',
  LOADING: 'loading',
  PLAYING: 'playing',
  TRANSITIONING: 'transitioning',
  PAUSED: 'paused',
  ENDED: 'ended',
  ERROR: 'error',
  UNAVAILABLE: 'unavailable'
})

export const QUESTION_TYPES = Object.freeze({
  SONG: 'SONG'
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
  [MUSICAL_SECTIONS.INSTRUMENTAL_BREAK]: 'Instrumental'
})

export const DIFFICULTY_LEVELS = Object.freeze({
  EASY: 'Easy',
  NORMAL: 'Normal',
  HARD: 'Hard'
})

export const BASE_POINTS_BY_DIFFICULTY = Object.freeze({
  [DIFFICULTY_LEVELS.EASY]: 100,
  [DIFFICULTY_LEVELS.NORMAL]: 150,
  [MUSICAL_SECTIONS.HARD]: 200,
  [DIFFICULTY_LEVELS.HARD]: 200
})

export const CHALLENGE_PRESETS = Object.freeze({
  OFF: 'off',
  LIGHT: 'light',
  NORMAL: 'normal',
  CHAOS: 'chaos'
})

export const CHALLENGE_TYPES = Object.freeze({
  SPEED_CHALLENGE: 'SPEED_CHALLENGE',
  SHORT_MEMORY: 'SHORT_MEMORY'
})

export const DEFAULT_PHASE1_CONFIG = Object.freeze({
  questionCount: 20,
  defaultAnswerTime: 30,
  questionCategory: QUESTION_TYPES.SONG,
  difficultyPreference: 'Automatic',
  challengePreset: CHALLENGE_PRESETS.NORMAL
})
