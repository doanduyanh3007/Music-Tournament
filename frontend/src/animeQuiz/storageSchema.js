/**
 * Versioned localStorage wrapper dedicated exclusively to Anime Music Quiz.
 * Keeps all quiz data isolated under `animeMusicQuiz.v1.*` keys.
 */

export const CURRENT_SCHEMA_VERSION = 1

export function createSafeStorage(storage = null) {
  if (storage) return storage
  try {
    if (typeof globalThis !== 'undefined' && globalThis.localStorage) {
      return globalThis.localStorage
    }
  } catch {
    // Ignore storage access errors
  }
  const memory = new Map()
  return {
    getItem: (k) => (memory.has(k) ? memory.get(k) : null),
    setItem: (k, v) => { memory.set(k, String(v)) },
    removeItem: (k) => { memory.delete(k) }
  }
}

export function writeVersionedData(storage, key, data, version = CURRENT_SCHEMA_VERSION) {
  const safe = createSafeStorage(storage)
  const envelope = {
    schemaVersion: version,
    updatedAt: new Date().toISOString(),
    data
  }
  try {
    safe.setItem(key, JSON.stringify(envelope))
    return true
  } catch {
    return false
  }
}

export function readVersionedData(storage, key, { defaultValue = null, migrate = null } = {}) {
  const safe = createSafeStorage(storage)
  try {
    const raw = safe.getItem(key)
    if (!raw) return defaultValue
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || !('schemaVersion' in parsed)) {
      return defaultValue
    }
    if (parsed.schemaVersion === CURRENT_SCHEMA_VERSION) {
      return parsed.data ?? defaultValue
    }
    if (typeof migrate === 'function') {
      const migrated = migrate(parsed.data, parsed.schemaVersion)
      writeVersionedData(safe, key, migrated, CURRENT_SCHEMA_VERSION)
      return migrated
    }
    return defaultValue
  } catch {
    return defaultValue
  }
}
