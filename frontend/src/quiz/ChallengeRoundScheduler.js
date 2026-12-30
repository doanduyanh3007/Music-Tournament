import { CHALLENGE_PRESETS, CHALLENGE_TYPES } from './types.js'
import { ChallengeRegistry } from './ChallengeRegistry.js'
import { shuffleArray } from './QuestionManager.js'

/**
 * Schedules Special Challenge Rounds across a quiz session.
 * Default Normal configuration: ~every 10 questions (2 in 20, 5 in 50, 10 in 100),
 * with slight position jitter and minimum spacing, avoiding repeats within a session.
 */
export class ChallengeRoundScheduler {
  constructor(registry = new ChallengeRegistry()) {
    this.registry = registry
  }

  /**
   * Computes target count of special challenges for a session length & preset.
   */
  computeTargetCount(totalQuestions, preset = CHALLENGE_PRESETS.NORMAL) {
    const total = Math.max(1, Number(totalQuestions) || 20)
    if (preset === CHALLENGE_PRESETS.OFF || total < 4) return 0
    if (preset === CHALLENGE_PRESETS.LIGHT) {
      return Math.max(1, Math.round(total / 18))
    }
    if (preset === CHALLENGE_PRESETS.CHAOS) {
      return Math.max(1, Math.round(total / 5))
    }
    // Normal: 20 -> 2, 50 -> 5, 100 -> 10 (1 per 10 questions)
    return Math.max(1, Math.round(total / 10))
  }

  /**
   * Generates a map of questionIndex (0-based) -> ChallengeDefinition.
   */
  schedule({
    questions = [],
    preset = CHALLENGE_PRESETS.NORMAL,
    micAvailable = false,
    cameraAvailable = false
  } = {}) {
    const total = questions.length
    const targetCount = this.computeTargetCount(total, preset)
    if (targetCount <= 0) return {}

    const basePool = this.registry.getCompatibleChallenges({
      micAvailable,
      cameraAvailable,
      hasInstrumental: true
    })
    if (basePool.length === 0) return {}

    const positions = this.#pickPositions(total, targetCount, preset)
    const scheduleMap = {}
    let availablePool = shuffleArray(basePool)

    for (let idx = 0; idx < positions.length; idx++) {
      const qIndex = positions[idx]
      const question = questions[qIndex]
      const songHasInstrumental = Boolean(question?.songSnapshot?.instrumentalUrl)

      // Prefer non-repeated challenges compatible with this specific question
      let candidateIdx = availablePool.findIndex((c) => {
        if (c.id === CHALLENGE_TYPES.INSTRUMENT_ONLY && !songHasInstrumental) {
          // Instrument Only can still run on songs with an instrumental break or fallback if needed,
          // but prefer songs with dedicated instrumentalUrl or fallback to another challenge
          return false
        }
        return true
      })

      // If pool exhausted without repeats, refill from compatible pool
      if (candidateIdx === -1) {
        availablePool = shuffleArray(basePool)
        candidateIdx = availablePool.findIndex((c) =>
          c.id !== CHALLENGE_TYPES.INSTRUMENT_ONLY || songHasInstrumental
        )
        if (candidateIdx === -1) candidateIdx = 0
      }

      const [chosen] = availablePool.splice(candidateIdx, 1)

      // Prefer placing Hardcore near the end of the session if selected
      scheduleMap[qIndex] = {
        ...chosen,
        questionIndex: qIndex,
        questionNumber: qIndex + 1
      }
    }

    return scheduleMap
  }

  /**
   * Selects well-spaced 0-based question indices with mild randomization.
   */
  #pickPositions(total, count, preset) {
    if (count >= total) {
      return Array.from({ length: total }, (_, i) => i)
    }

    const minSpacing = preset === CHALLENGE_PRESETS.CHAOS ? 2 : 4
    const interval = total / count
    const positions = []

    for (let k = 0; k < count; k++) {
      // Place inside each bucket [k*interval, (k+1)*interval), avoiding question 0 on normal/light
      const start = Math.floor(k * interval)
      const end = Math.min(total - 1, Math.floor((k + 1) * interval) - 1)
      const minAllowed = k === 0 && total >= 6 && preset !== CHALLENGE_PRESETS.CHAOS
        ? Math.max(start, 2)
        : start

      const prev = positions.length > 0 ? positions[positions.length - 1] : -minSpacing
      const low = Math.max(minAllowed, prev + minSpacing)
      const high = Math.max(low, end)

      if (low < total) {
        const picked = low + Math.floor(Math.random() * (Math.min(high, total - 1) - low + 1))
        positions.push(picked)
      }
    }

    return positions
  }

  /**
   * Replaces an incompatible challenge at runtime (e.g., if user denies camera/mic
   * right before a challenge starts) without interrupting gameplay.
   */
  pickReplacementChallenge({
    usedChallengeIds = [],
    micAvailable = false,
    cameraAvailable = false,
    hasInstrumental = false
  } = {}) {
    const compatible = this.registry.getCompatibleChallenges({
      micAvailable,
      cameraAvailable,
      hasInstrumental
    })
    if (compatible.length === 0) return null
    const unused = compatible.filter((c) => !usedChallengeIds.includes(c.id))
    const pool = unused.length > 0 ? unused : compatible
    return pool[Math.floor(Math.random() * pool.length)]
  }
}
