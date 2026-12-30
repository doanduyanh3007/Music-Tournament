import { createSafeStorage } from './types.js'

const ACTIVE_SESSION_KEY = 'animeMusicQuiz.activeSession.v1'

/**
 * Persists and restores long-running single-player quiz sessions in localStorage
 * so refreshing or pausing never loses progress.
 */
export class SessionPersistenceService {
  constructor(storage = null) {
    this.storage = createSafeStorage(storage)
  }

  saveSession(sessionState) {
    if (!sessionState || sessionState.status === 'finished') {
      this.clearSession()
      return
    }
    try {
      const payload = {
        ...sessionState,
        savedAt: new Date().toISOString()
      }
      this.storage.setItem(ACTIVE_SESSION_KEY, JSON.stringify(payload))
    } catch {
      // Ignore storage quota issues
    }
  }

  loadSession() {
    try {
      const raw = this.storage.getItem(ACTIVE_SESSION_KEY)
      if (!raw) return null
      const parsed = JSON.parse(raw)
      if (!parsed || !Array.isArray(parsed.questions) || parsed.questions.length === 0) {
        return null
      }
      if (parsed.status === 'finished') return null
      return parsed
    } catch {
      return null
    }
  }

  hasSavedSession() {
    return this.loadSession() !== null
  }

  clearSession() {
    try {
      this.storage.removeItem(ACTIVE_SESSION_KEY)
    } catch {
      // Ignore
    }
  }
}
