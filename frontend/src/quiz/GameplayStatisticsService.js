import { DIFFICULTY_LEVELS, createSafeStorage } from './types.js'

const STATS_KEY = 'animeMusicQuiz.playerStats.v1'

function createDefaultStats() {
  return {
    personalBest: {
      highestSessionScore: 0,
      highestAccuracy: 0,
      bestStreak: 0,
      bestByDifficulty: {
        [DIFFICULTY_LEVELS.EASY]: { correct: 0, total: 0, bestAccuracy: 0 },
        [DIFFICULTY_LEVELS.NORMAL]: { correct: 0, total: 0, bestAccuracy: 0 },
        [DIFFICULTY_LEVELS.HARD]: { correct: 0, total: 0, bestAccuracy: 0 }
      }
    },
    lifetime: {
      sessionsCompleted: 0,
      totalAnswered: 0,
      totalCorrect: 0,
      totalIncorrect: 0,
      totalUnanswered: 0,
      totalResponseTime: 0,
      challengesAttempted: 0,
      challengesPassed: 0,
      totalChallengeBonus: 0
    },
    songCollection: {}, // songId -> { songId, title, animeTitle, artist, category, correctCount, incorrectCount, unansweredCount, lastStatus, lastPlayedAt }
    recentSessions: []
  }
}

/**
 * Tracks single-player Personal Best, Song Collection history,
 * accuracy, average response time, missed songs, and challenge completion rate.
 */
export class GameplayStatisticsService {
  constructor(storage = null) {
    this.storage = createSafeStorage(storage)
    this.stats = this.#load()
  }

  #load() {
    try {
      const raw = this.storage.getItem(STATS_KEY)
      if (raw) {
        const parsed = JSON.parse(raw)
        const defaults = createDefaultStats()
        return {
          personalBest: {
            ...defaults.personalBest,
            ...(parsed.personalBest || {}),
            bestByDifficulty: {
              ...defaults.personalBest.bestByDifficulty,
              ...(parsed.personalBest?.bestByDifficulty || {})
            }
          },
          lifetime: { ...defaults.lifetime, ...(parsed.lifetime || {}) },
          songCollection: parsed.songCollection || {},
          recentSessions: Array.isArray(parsed.recentSessions) ? parsed.recentSessions : []
        }
      }
    } catch {
      // Fallback to fresh stats
    }
    return createDefaultStats()
  }

  #save() {
    try {
      this.storage.setItem(STATS_KEY, JSON.stringify(this.stats))
    } catch {
      // Ignore storage failures
    }
  }

  /**
   * Records a single answered or timed-out question immediately.
   */
  recordQuestionResult({ song, status, responseTime, difficultyLevel, currentStreak, challengeResult }) {
    const l = this.stats.lifetime
    if (status === 'correct') {
      l.totalAnswered += 1
      l.totalCorrect += 1
      l.totalResponseTime += Math.max(0, Number(responseTime) || 0)
    } else if (status === 'incorrect') {
      l.totalAnswered += 1
      l.totalIncorrect += 1
      l.totalResponseTime += Math.max(0, Number(responseTime) || 0)
    } else if (status === 'unanswered') {
      l.totalUnanswered += 1
    }

    if (currentStreak > this.stats.personalBest.bestStreak) {
      this.stats.personalBest.bestStreak = currentStreak
    }

    if (difficultyLevel && this.stats.personalBest.bestByDifficulty[difficultyLevel]) {
      const diffBucket = this.stats.personalBest.bestByDifficulty[difficultyLevel]
      diffBucket.total += 1
      if (status === 'correct') diffBucket.correct += 1
      const acc = diffBucket.total > 0 ? Math.round((diffBucket.correct / diffBucket.total) * 100) : 0
      if (acc > diffBucket.bestAccuracy) diffBucket.bestAccuracy = acc
    }

    if (challengeResult) {
      l.challengesAttempted += 1
      if (challengeResult.passed) {
        l.challengesPassed += 1
        l.totalChallengeBonus += challengeResult.bonusAwarded || 0
      }
    }

    if (song?.id) {
      const prev = this.stats.songCollection[song.id] || {
        songId: song.id,
        title: song.title,
        animeTitle: song.animeTitle,
        artist: song.artist,
        category: song.category,
        videoUrl: song.videoUrl,
        videoSourceType: song.videoSourceType,
        clipStart: song.clipStart,
        clipDuration: song.clipDuration,
        correctCount: 0,
        incorrectCount: 0,
        unansweredCount: 0,
        lastStatus: status,
        lastPlayedAt: null
      }
      prev.title = song.title
      prev.animeTitle = song.animeTitle
      prev.artist = song.artist
      prev.category = song.category
      prev.videoUrl = song.videoUrl
      prev.videoSourceType = song.videoSourceType
      prev.clipStart = song.clipStart
      prev.clipDuration = song.clipDuration
      if (status === 'correct') prev.correctCount += 1
      else if (status === 'incorrect') prev.incorrectCount += 1
      else prev.unansweredCount += 1
      prev.lastStatus = status
      prev.lastPlayedAt = new Date().toISOString()
      this.stats.songCollection[song.id] = prev
    }

    this.#save()
  }

  /**
   * Finalizes a completed session into Personal Best & recent session logs.
   */
  recordSessionSummary(summary) {
    this.stats.lifetime.sessionsCompleted += 1
    const pb = this.stats.personalBest
    if (summary.totalScore > pb.highestSessionScore) {
      pb.highestSessionScore = summary.totalScore
    }
    if (summary.accuracy > pb.highestAccuracy) {
      pb.highestAccuracy = summary.accuracy
    }
    if (summary.bestStreak > pb.bestStreak) {
      pb.bestStreak = summary.bestStreak
    }

    this.stats.recentSessions = [
      {
        id: summary.sessionId,
        date: new Date().toISOString(),
        totalQuestions: summary.totalQuestions,
        totalScore: summary.totalScore,
        quizPoints: summary.quizPoints,
        challengeBonus: summary.challengeBonus,
        accuracy: summary.accuracy,
        bestStreak: summary.bestStreak,
        averageResponseTime: summary.averageResponseTime
      },
      ...this.stats.recentSessions
    ].slice(0, 20)

    this.#save()
  }

  getSummary() {
    const l = this.stats.lifetime
    const totalAttempted = l.totalCorrect + l.totalIncorrect + l.totalUnanswered
    const accuracy = totalAttempted > 0 ? Math.round((l.totalCorrect / totalAttempted) * 100) : 0
    const avgResponseTime = l.totalAnswered > 0 ? Number((l.totalResponseTime / l.totalAnswered).toFixed(1)) : 0
    const challengeRate = l.challengesAttempted > 0 ? Math.round((l.challengesPassed / l.challengesAttempted) * 100) : 0

    const collection = Object.values(this.stats.songCollection)
    const identifiedSongs = collection.filter((c) => c.correctCount > 0)
    const missedSongs = collection
      .filter((c) => c.incorrectCount > 0 || c.unansweredCount > 0)
      .sort((a, b) => (b.incorrectCount + b.unansweredCount) - (a.incorrectCount + a.unansweredCount))
    const unansweredSongs = collection.filter((c) => c.unansweredCount > 0 && c.correctCount === 0)

    return {
      personalBest: { ...this.stats.personalBest },
      lifetime: {
        ...l,
        accuracy,
        averageResponseTime: avgResponseTime,
        challengeCompletionRate: challengeRate
      },
      collection,
      identifiedSongs,
      missedSongs,
      unansweredSongs,
      recentSessions: this.stats.recentSessions
    }
  }

  resetAll() {
    this.stats = createDefaultStats()
    this.#save()
  }
}
