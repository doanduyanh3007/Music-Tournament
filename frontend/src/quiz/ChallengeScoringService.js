import { BASE_POINTS_BY_DIFFICULTY, DEFAULT_CHALLENGE_BONUSES, DIFFICULTY_LEVELS } from './types.js'

/**
 * Computes normal quiz points and Special Challenge bonuses separately.
 * A confirmed violation forfeits ONLY the challenge bonus; earned music recognition
 * points are always preserved.
 */
export class ChallengeScoringService {
  constructor(customBonuses = {}) {
    this.bonuses = {
      NORMAL: customBonuses.NORMAL ?? DEFAULT_CHALLENGE_BONUSES.NORMAL,
      DIFFICULT: customBonuses.DIFFICULT ?? DEFAULT_CHALLENGE_BONUSES.DIFFICULT,
      HARDCORE: customBonuses.HARDCORE ?? DEFAULT_CHALLENGE_BONUSES.HARDCORE
    }
  }

  /**
   * Evaluates normal music-recognition points for a single question.
   */
  calculateQuestionPoints({
    isCorrect,
    difficultyLevel = DIFFICULTY_LEVELS.NORMAL,
    timeRemaining = 0,
    totalTime = 30,
    hintsUsed = 0
  }) {
    if (!isCorrect) {
      return {
        basePoints: 0,
        speedBonus: 0,
        hintPenaltyMultiplier: 1,
        totalQuizPoints: 0
      }
    }

    const basePoints = BASE_POINTS_BY_DIFFICULTY[difficultyLevel] ?? BASE_POINTS_BY_DIFFICULTY[DIFFICULTY_LEVELS.NORMAL]
    const ratio = totalTime > 0 ? Math.max(0, Math.min(1, timeRemaining / totalTime)) : 0
    const rawSpeedBonus = Math.round(ratio * 100)

    // Hints reduce potential speed bonus (35% per hint, up to 70% reduction)
    const hintReduction = Math.min(0.7, Math.max(0, hintsUsed) * 0.35)
    const speedBonus = Math.round(rawSpeedBonus * (1 - hintReduction))

    return {
      basePoints,
      speedBonus,
      hintPenaltyMultiplier: Number((1 - hintReduction).toFixed(2)),
      totalQuizPoints: basePoints + speedBonus
    }
  }

  /**
   * Evaluates the Special Challenge bonus independently from normal quiz points.
   * Violated challenges award 0 bonus without reducing previously earned quiz points.
   */
  calculateChallengeBonus({
    challenge,
    violated = false,
    answeredCorrectly = false
  }) {
    if (!challenge) {
      return {
        eligibleBonus: 0,
        awardedBonus: 0,
        passed: false,
        reason: 'No active challenge'
      }
    }

    const eligibleBonus = this.bonuses[challenge.tier] ?? challenge.bonusPoints ?? DEFAULT_CHALLENGE_BONUSES.NORMAL

    if (violated) {
      return {
        eligibleBonus,
        awardedBonus: 0,
        passed: false,
        reason: 'Challenge rule violation confirmed — challenge bonus forfeited (quiz points preserved).'
      }
    }

    // Passing the challenge condition (and completing the round; for non-behavioral challenges like Blind Guess / Speed Challenge, answering correctly earns the bonus)
    const behavioralOnly = ['NO_SINGING', 'NO_DANCING', 'POKER_FACE', 'STILL_MODE', 'HARDCORE'].includes(challenge.id)
    const passed = behavioralOnly ? true : answeredCorrectly

    return {
      eligibleBonus,
      awardedBonus: passed ? eligibleBonus : 0,
      passed,
      reason: passed
        ? `Challenge completed! +${eligibleBonus} bonus points.`
        : 'Challenge round missed — no challenge bonus awarded.'
    }
  }
}
