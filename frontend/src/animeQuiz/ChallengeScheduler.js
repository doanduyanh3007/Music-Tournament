import { CHALLENGE_PRESETS, CHALLENGE_TYPES } from './types.js'

/**
 * MVP Special Challenge definitions & scheduler.
 * Prioritizes Speed Challenge and Short Memory Challenge while keeping the
 * central 16:9 YouTube/MP4 video visible and Challenge Bonus strictly separate.
 */
export const MVP_CHALLENGES = Object.freeze({
  [CHALLENGE_TYPES.SPEED_CHALLENGE]: {
    id: CHALLENGE_TYPES.SPEED_CHALLENGE,
    name: 'Speed Challenge',
    icon: '⚡',
    bonusPoints: 75,
    timeLimitOverride: 7,
    clipDurationOverride: 7,
    stopBeforeAnswer: false,
    description: 'Shorter 7-second clip and answer timer! Earn +75 Challenge Bonus on a correct answer.'
  },
  [CHALLENGE_TYPES.SHORT_MEMORY]: {
    id: CHALLENGE_TYPES.SHORT_MEMORY,
    name: 'Short Memory Challenge',
    icon: '🧠',
    bonusPoints: 50,
    timeLimitOverride: null,
    clipDurationOverride: 5,
    stopBeforeAnswer: true,
    description: 'Playback stops after 5 seconds — identify the song from memory for +50 Challenge Bonus!'
  }
})

export class ChallengeScheduler {
  computeTargetCount(totalQuestions, preset = CHALLENGE_PRESETS.NORMAL) {
    const total = Math.max(1, Number(totalQuestions) || 20)
    if (preset === CHALLENGE_PRESETS.OFF || total < 4) return 0
    if (preset === CHALLENGE_PRESETS.LIGHT) return Math.max(1, Math.round(total / 12))
    if (preset === CHALLENGE_PRESETS.CHAOS) return Math.max(1, Math.round(total / 4))
    // Normal: ~every 8-10 questions (2 in 20, 5 in 50, 10 in 100)
    return Math.max(1, Math.round(total / 10))
  }

  /**
   * Assigns non-adjacent challenge rounds keyed by 0-based question index,
   * alternating between Speed Challenge and Short Memory to avoid repeats.
   */
  schedule(totalQuestions, preset = CHALLENGE_PRESETS.NORMAL) {
    const count = this.computeTargetCount(totalQuestions, preset)
    if (count <= 0) return {}

    const pool = [
      MVP_CHALLENGES[CHALLENGE_TYPES.SPEED_CHALLENGE],
      MVP_CHALLENGES[CHALLENGE_TYPES.SHORT_MEMORY]
    ]

    const minSpacing = preset === CHALLENGE_PRESETS.CHAOS ? 2 : 3
    const interval = totalQuestions / count
    const scheduleMap = {}
    let lastIndex = -minSpacing
    let prevType = null

    for (let k = 0; k < count; k++) {
      const start = Math.floor(k * interval)
      const end = Math.min(totalQuestions - 1, Math.floor((k + 1) * interval) - 1)
      const low = Math.max(k === 0 && totalQuestions >= 6 ? 1 : start, lastIndex + minSpacing)
      if (low >= totalQuestions) break

      const high = Math.max(low, end)
      const chosenIndex = low + Math.floor(Math.random() * (Math.min(high, totalQuestions - 1) - low + 1))

      // Alternate challenge types to avoid repeating back-to-back
      const nextChoice = prevType === pool[0].id ? pool[1] : prevType === pool[1].id ? pool[0] : pool[k % pool.length]
      prevType = nextChoice.id
      lastIndex = chosenIndex

      scheduleMap[chosenIndex] = {
        ...nextChoice,
        questionIndex: chosenIndex
      }
    }

    return scheduleMap
  }

  /**
   * Evaluates separate Challenge Bonus without ever penalizing earned Quiz Score.
   */
  static scoreChallenge({ challenge, isCorrect }) {
    if (!challenge) {
      return { eligibleBonus: 0, awardedBonus: 0, passed: false }
    }
    const eligibleBonus = challenge.bonusPoints || 0
    const passed = Boolean(isCorrect)
    return {
      eligibleBonus,
      awardedBonus: passed ? eligibleBonus : 0,
      passed
    }
  }
}
