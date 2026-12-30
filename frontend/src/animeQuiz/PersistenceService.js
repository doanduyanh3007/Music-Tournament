import { DIFFICULTY_LEVELS, STORAGE_KEYS } from './types.js'
import { readVersionedData, writeVersionedData } from './storageSchema.js'

function createDefaultStats() {
  return {
    personalBest: {
      highestSessionScore: 0,
      highestAccuracy: 0,
      bestStreak: 0
    },
    lifetime: {
      sessionsCompleted: 0,
      totalCorrect: 0,
      totalIncorrect: 0,
      totalUnanswered: 0,
      totalResponseTime: 0,
      totalAnswered: 0,
      challengesAttempted: 0,
      challengesPassed: 0,
      totalChallengeBonus: 0
    },
    songHistory: {}, // songId -> { songId, title, animeTitle, artist, correctCount, incorrectCount, unansweredCount }
    recentSessions: [] // latest session summaries including incorrectQuestions for review
  }
}

/**
 * Versioned persistence for Personal Best, gameplay statistics,
 * song collection history, and active session recovery across accidental refreshes.
 */
export class PersistenceService {
  constructor(storage = null) {
    this.storage = storage
    this.stats = this.#loadStats()
  }

  #loadStats() {
    const defaults = createDefaultStats()
    const loaded = readVersionedData(this.storage, STORAGE_KEYS.STATS, {
      defaultValue: defaults
    })
    if (!loaded || typeof loaded !== 'object') return defaults
    return {
      personalBest: { ...defaults.personalBest, ...(loaded.personalBest || {}) },
      lifetime: { ...defaults.lifetime, ...(loaded.lifetime || {}) },
      songHistory: loaded.songHistory && typeof loaded.songHistory === 'object' ? loaded.songHistory : {},
      recentSessions: Array.isArray(loaded.recentSessions) ? loaded.recentSessions : []
    }
  }

  #saveStats() {
    writeVersionedData(this.storage, STORAGE_KEYS.STATS, this.stats)
  }

  recordQuestionOutcome({ song, status, responseTime, currentStreak, challengePassed, challengeBonusAwarded }) {
    const l = this.stats.lifetime
    if (status === 'correct') {
      l.totalCorrect += 1
      l.totalAnswered += 1
      l.totalResponseTime += Math.max(0, Number(responseTime) || 0)
    } else if (status === 'incorrect') {
      l.totalIncorrect += 1
      l.totalAnswered += 1
      l.totalResponseTime += Math.max(0, Number(responseTime) || 0)
    } else {
      l.totalUnanswered += 1
    }

    if (currentStreak > this.stats.personalBest.bestStreak) {
      this.stats.personalBest.bestStreak = currentStreak
    }

    if (challengePassed !== null && challengePassed !== undefined) {
      l.challengesAttempted += 1
      if (challengePassed) {
        l.challengesPassed += 1
        l.totalChallengeBonus += Number(challengeBonusAwarded) || 0
      }
    }

    if (song?.id) {
      const prev = this.stats.songHistory[song.id] || {
        songId: song.id,
        title: song.title,
        animeTitle: song.animeTitle || '',
        artist: song.artist || '',
        correctCount: 0,
        incorrectCount: 0,
        unansweredCount: 0
      }
      prev.title = song.title
      prev.animeTitle = song.animeTitle || ''
      prev.artist = song.artist || ''
      if (status === 'correct') prev.correctCount += 1
      else if (status === 'incorrect') prev.incorrectCount += 1
      else prev.unansweredCount += 1
      this.stats.songHistory[song.id] = prev
    }

    this.#saveStats()
  }

  recordSessionComplete(summary) {
    if (!summary) return
    this.stats.lifetime.sessionsCompleted += 1
    const totalSessionScore = (summary.quizScore || 0) + (summary.challengeBonus || 0)
    if (totalSessionScore > this.stats.personalBest.highestSessionScore) {
      this.stats.personalBest.highestSessionScore = totalSessionScore
    }
    if ((summary.accuracy || 0) > this.stats.personalBest.highestAccuracy) {
      this.stats.personalBest.highestAccuracy = summary.accuracy
    }
    if ((summary.bestStreak || 0) > this.stats.personalBest.bestStreak) {
      this.stats.personalBest.bestStreak = summary.bestStreak
    }

    this.stats.recentSessions = [
      {
        sessionId: summary.sessionId,
        completedAt: new Date().toISOString(),
        totalQuestions: summary.totalQuestions,
        quizScore: summary.quizScore,
        challengeBonus: summary.challengeBonus || 0,
        totalScore: totalSessionScore,
        accuracy: summary.accuracy,
        bestStreak: summary.bestStreak,
        averageResponseTime: summary.averageResponseTime,
        byDifficulty: summary.byDifficulty || {
          [DIFFICULTY_LEVELS.EASY]: { total: 0, correct: 0, accuracy: 0 },
          [DIFFICULTY_LEVELS.NORMAL]: { total: 0, correct: 0, accuracy: 0 },
          [DIFFICULTY_LEVELS.HARD]: { total: 0, correct: 0, accuracy: 0 }
        },
        incorrectQuestions: (summary.incorrectQuestions || []).slice(0, 100)
      },
      ...this.stats.recentSessions
    ].slice(0, 10)

    this.#saveStats()
  }

  getStatsSummary() {
    const l = this.stats.lifetime
    const totalSeen = l.totalCorrect + l.totalIncorrect + l.totalUnanswered
    const accuracy = totalSeen > 0 ? Math.round((l.totalCorrect / totalSeen) * 100) : 0
    const avgResponseTime = l.totalAnswered > 0 ? Number((l.totalResponseTime / l.totalAnswered).toFixed(1)) : 0
    const challengeRate = l.challengesAttempted > 0 ? Math.round((l.challengesPassed / l.challengesAttempted) * 100) : 0

    return {
      personalBest: { ...this.stats.personalBest },
      lifetime: {
        ...l,
        accuracy,
        averageResponseTime: avgResponseTime,
        challengeCompletionRate: challengeRate
      },
      songHistory: Object.values(this.stats.songHistory),
      recentSessions: this.stats.recentSessions
    }
  }

  saveActiveSession(sessionState) {
    if (!sessionState || sessionState.status === 'completed') {
      this.clearActiveSession()
      return
    }
    writeVersionedData(this.storage, STORAGE_KEYS.ACTIVE_SESSION, sessionState)
  }

  loadActiveSession() {
    const parsed = readVersionedData(this.storage, STORAGE_KEYS.ACTIVE_SESSION, {
      defaultValue: null
    })
    if (!parsed || !Array.isArray(parsed.questions) || parsed.questions.length === 0) {
      return null
    }
    if (parsed.status === 'completed') return null
    return parsed
  }

  clearActiveSession() {
    try {
      const storage = this.storage || (typeof globalThis !== 'undefined' ? globalThis.localStorage : null)
      storage?.removeItem?.(STORAGE_KEYS.ACTIVE_SESSION)
    } catch {
      // Ignore
    }
  }

  resetStats() {
    this.stats = createDefaultStats()
    this.#saveStats()
  }
}
