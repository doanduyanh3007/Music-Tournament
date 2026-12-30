import { CHALLENGE_TYPES, DEFAULT_CHALLENGE_BONUSES } from './types.js'

/**
 * Registry of all 9 Special Challenge types with rules, permissions,
 * bonus tiers, and playback modifiers.
 */
export const CHALLENGE_DEFINITIONS = Object.freeze({
  [CHALLENGE_TYPES.NO_SINGING]: {
    id: CHALLENGE_TYPES.NO_SINGING,
    name: 'No Singing',
    icon: '🎤',
    tier: 'DIFFICULT',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.DIFFICULT,
    summary: 'Do not sing, hum, or vocalize along with the music.',
    rules: [
      'Listen quietly without singing, humming, or whistling.',
      'Optional microphone monitoring checks sustained vocal pitch activity.',
      'Single brief noises or background audio bleed are ignored.'
    ],
    requiresMic: true,
    requiresCamera: false,
    experimental: false,
    playbackMode: 'normal',
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.NO_DANCING]: {
    id: CHALLENGE_TYPES.NO_DANCING,
    name: 'No Dancing',
    icon: '🕺',
    tier: 'DIFFICULT',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.DIFFICULT,
    summary: 'Resist the rhythm! Do not dance or bob rhythmically to the beat.',
    rules: [
      'Avoid rhythmic head-bobbing, arm waving, or dancing.',
      'Optional webcam pose tracking distinguishes sustained rhythmic motion from normal posture shifts.',
      'Keep upper-body movement calm until you answer.'
    ],
    requiresMic: false,
    requiresCamera: true,
    experimental: false,
    playbackMode: 'normal',
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.POKER_FACE]: {
    id: CHALLENGE_TYPES.POKER_FACE,
    name: 'Poker Face',
    icon: '😐',
    tier: 'NORMAL',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.NORMAL,
    summary: 'Keep a neutral facial expression while watching the anime MV.',
    rules: [
      'Maintain a calm, neutral expression without smiling or reacting.',
      'Experimental facial expression tracking via webcam (probabilistic; false triggers are guarded by duration thresholds).'
    ],
    requiresMic: false,
    requiresCamera: true,
    experimental: true,
    playbackMode: 'normal',
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.STILL_MODE]: {
    id: CHALLENGE_TYPES.STILL_MODE,
    name: 'Still Mode',
    icon: '🗿',
    tier: 'NORMAL',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.NORMAL,
    summary: 'Remain relatively still while listening to the clip.',
    rules: [
      'Stay steady in front of your camera.',
      'Normal small micro-movements and breathing are ignored.',
      'Large sustained body movement triggers a violation.'
    ],
    requiresMic: false,
    requiresCamera: true,
    experimental: false,
    playbackMode: 'normal',
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.BLIND_GUESS]: {
    id: CHALLENGE_TYPES.BLIND_GUESS,
    name: 'Blind Guess',
    icon: '🙈',
    tier: 'NORMAL',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.NORMAL,
    summary: 'The anime video is hidden! Identify the song using audio alone.',
    rules: [
      'Visual video footage is concealed behind a neutral audio interface.',
      'Rely purely on your ears and memory.'
    ],
    requiresMic: false,
    requiresCamera: false,
    experimental: false,
    playbackMode: 'blind',
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.SPEED_CHALLENGE]: {
    id: CHALLENGE_TYPES.SPEED_CHALLENGE,
    name: 'Speed Challenge',
    icon: '⚡',
    tier: 'DIFFICULT',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.DIFFICULT,
    summary: 'Lightning round! You only have 6 seconds to lock in your answer.',
    rules: [
      'Answer timer is reduced to 6 seconds.',
      'React instantly as soon as the clip begins!'
    ],
    requiresMic: false,
    requiresCamera: false,
    experimental: false,
    playbackMode: 'normal',
    timeLimitOverride: 6
  },
  [CHALLENGE_TYPES.INSTRUMENT_ONLY]: {
    id: CHALLENGE_TYPES.INSTRUMENT_ONLY,
    name: 'Instrument Only',
    icon: '🎸',
    tier: 'DIFFICULT',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.DIFFICULT,
    summary: 'Listen to an instrumental version or intro break and name the original song.',
    rules: [
      'Vocals are stripped or bypassed using a prepared instrumental clip.',
      'Identify the original anime song title, anime, or artist.'
    ],
    requiresMic: false,
    requiresCamera: false,
    experimental: false,
    playbackMode: 'instrumental',
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.SHORT_MEMORY]: {
    id: CHALLENGE_TYPES.SHORT_MEMORY,
    name: 'Short Memory',
    icon: '🧠',
    tier: 'NORMAL',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.NORMAL,
    summary: 'Hear a brief 4-second snippet before playback stops—then answer from memory!',
    rules: [
      'Only a 4-second music excerpt plays.',
      'Once playback stops, recall the track and pick the right choice.'
    ],
    requiresMic: false,
    requiresCamera: false,
    experimental: false,
    playbackMode: 'short_memory',
    shortClipDuration: 4,
    timeLimitOverride: null
  },
  [CHALLENGE_TYPES.HARDCORE]: {
    id: CHALLENGE_TYPES.HARDCORE,
    name: 'Hardcore Finale',
    icon: '🔥',
    tier: 'HARDCORE',
    defaultBonus: DEFAULT_CHALLENGE_BONUSES.HARDCORE,
    summary: 'Ultimate self-control: No Singing AND No Dancing at the same time!',
    rules: [
      'Both microphone vocal detection and webcam dance detection are active.',
      'Do not sing, hum, or dance rhythmically until your answer is locked.'
    ],
    requiresMic: true,
    requiresCamera: true,
    experimental: false,
    playbackMode: 'normal',
    timeLimitOverride: null
  }
})

export class ChallengeRegistry {
  constructor(customBonuses = {}) {
    this.bonuses = {
      NORMAL: customBonuses.NORMAL ?? DEFAULT_CHALLENGE_BONUSES.NORMAL,
      DIFFICULT: customBonuses.DIFFICULT ?? DEFAULT_CHALLENGE_BONUSES.DIFFICULT,
      HARDCORE: customBonuses.HARDCORE ?? DEFAULT_CHALLENGE_BONUSES.HARDCORE
    }
  }

  getAll() {
    return Object.values(CHALLENGE_DEFINITIONS).map((def) => ({
      ...def,
      bonusPoints: this.bonuses[def.tier] ?? def.defaultBonus
    }))
  }

  getById(id) {
    const def = CHALLENGE_DEFINITIONS[id]
    if (!def) return null
    return {
      ...def,
      bonusPoints: this.bonuses[def.tier] ?? def.defaultBonus
    }
  }

  /**
   * Returns challenges compatible with the user's granted device permissions
   * and optional question/song capability.
   */
  getCompatibleChallenges({
    micAvailable = false,
    cameraAvailable = false,
    hasInstrumental = true
  } = {}) {
    return this.getAll().filter((c) => {
      if (c.requiresMic && !micAvailable) return false
      if (c.requiresCamera && !cameraAvailable) return false
      if (c.id === CHALLENGE_TYPES.INSTRUMENT_ONLY && !hasInstrumental) return false
      return true
    })
  }
}
