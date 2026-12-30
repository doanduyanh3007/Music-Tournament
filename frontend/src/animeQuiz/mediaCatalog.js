import {
  MEDIA_STATUS,
  MUSICAL_SECTIONS,
  RECORD_ORIGINS,
  STORAGE_KEYS,
  VIDEO_SOURCE_TYPES
} from './types.js'
import { readVersionedData, writeVersionedData } from './storageSchema.js'
import { extractYouTubeId, inferVideoSourceType } from './VideoPlayerManager.js'
import { normalizeText, recordingKey } from '../songInput.js'

/**
 * Song Catalog & Existing Music Library Integration Service.
 *
 * - Reuses existing Music-Tournament songs (`/api/quiz/songs` and `/api/tournaments`)
 *   and live `/api/search` results without duplicating MusicManager or altering original songs.
 * - Strictly separates YouTube video playback URLs from Apple/iTunes audio preview URLs
 *   (audio previews are never treated as full songs or YouTube video substitutes).
 * - Deduplicates reliably via `sourceRefId`, `recordingKey(url)`, and normalized title+artist.
 * - Never seeds fabricated songs or fake URLs.
 */
export class MediaCatalog {
  constructor(storage = null) {
    this.storage = storage
    this.records = this.#load()
  }

  #load() {
    const data = readVersionedData(this.storage, STORAGE_KEYS.SONGS, {
      defaultValue: []
    })
    return Array.isArray(data) ? data.map((item) => this.#normalize(item)) : []
  }

  #save() {
    writeVersionedData(this.storage, STORAGE_KEYS.SONGS, this.records)
  }

  #normalize(raw) {
    const videoUrl = String(raw.videoUrl || '').trim()
    const audioPreviewUrl = String(raw.audioPreviewUrl || raw.previewUrl || '').trim()
    const inferredType = raw.videoSourceType || inferVideoSourceType(videoUrl)
    const ytId = inferredType === VIDEO_SOURCE_TYPES.YOUTUBE ? extractYouTubeId(videoUrl) : ''
    const hasPlayableVideo = Boolean(
      (inferredType === VIDEO_SOURCE_TYPES.YOUTUBE && ytId) ||
      (inferredType === VIDEO_SOURCE_TYPES.MP4 && videoUrl)
    )

    const origin = Object.values(RECORD_ORIGINS).includes(raw.recordOrigin)
      ? raw.recordOrigin
      : (raw.recordOrigin === 'backend_readonly' ? RECORD_ORIGINS.IMPORTED_QUIZ : RECORD_ORIGINS.USER)

    let mediaStatus = raw.mediaStatus
    if (!mediaStatus || !Object.values(MEDIA_STATUS).includes(mediaStatus)) {
      if (inferredType === VIDEO_SOURCE_TYPES.YOUTUBE && ytId) {
        mediaStatus = raw.availabilityStatus === 'unavailable' ? MEDIA_STATUS.UNAVAILABLE : MEDIA_STATUS.VERIFIED_YOUTUBE
      } else if (inferredType === VIDEO_SOURCE_TYPES.MP4 && videoUrl) {
        mediaStatus = raw.availabilityStatus === 'unavailable' ? MEDIA_STATUS.UNAVAILABLE : MEDIA_STATUS.VERIFIED_MP4
      } else if (audioPreviewUrl) {
        mediaStatus = MEDIA_STATUS.AUDIO_PREVIEW_ONLY
      } else {
        mediaStatus = MEDIA_STATUS.NEEDS_MEDIA_CONFIG
      }
    }

    const segments = normalizeSegments(raw.segments, raw.clipStart, raw.clipDuration, raw.musicalSection)
    const primary = segments[0]

    const hasExplicitFamiliarity = raw.familiarity !== undefined && raw.familiarity !== null && raw.familiarity !== ''
    const hasExplicitRecognizability = raw.recognizability !== undefined && raw.recognizability !== null && raw.recognizability !== ''
    const hasExplicitPopularity = raw.popularity !== undefined && raw.popularity !== null && raw.popularity !== ''

    return {
      id: raw.id || `aq-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      sourceRefId: raw.sourceRefId ? String(raw.sourceRefId) : null,
      title: String(raw.title || '').trim(),
      romajiTitle: String(raw.romajiTitle || '').trim(),
      animeTitle: String(raw.animeTitle || '').trim(),
      artist: String(raw.artist || '').trim(),
      category: String(raw.category || 'OP').trim(),
      videoUrl: hasPlayableVideo ? videoUrl : '',
      videoSourceType: hasPlayableVideo ? inferredType : '',
      youtubeId: ytId || '',
      audioPreviewUrl,
      artworkUrl: String(raw.artworkUrl || '').trim(),
      clipStart: primary.start,
      clipDuration: primary.duration,
      musicalSection: primary.label || raw.musicalSection || MUSICAL_SECTIONS.CHORUS,
      segments,
      familiarity: hasExplicitFamiliarity ? clamp100(raw.familiarity) : null,
      recognizability: hasExplicitRecognizability ? clamp100(raw.recognizability) : null,
      popularity: hasExplicitPopularity ? clamp100(raw.popularity) : null,
      lyricsHint: String(raw.lyricsHint || '').trim(),
      clipVariations: Array.isArray(raw.clipVariations) ? raw.clipVariations : [],
      recordOrigin: origin,
      sourceAttribution: String(raw.sourceAttribution || (origin === RECORD_ORIGINS.USER ? 'User-supplied media' : origin)).trim(),
      mediaVerified: raw.mediaVerified !== undefined ? Boolean(raw.mediaVerified) : hasPlayableVideo,
      mediaStatus,
      availabilityStatus: raw.availabilityStatus || (hasPlayableVideo ? 'available' : 'unavailable')
    }
  }

  getAll() {
    return this.records.map((r) => ({ ...r, segments: r.segments.map((s) => ({ ...s })) }))
  }

  getById(id) {
    const found = this.records.find((r) => r.id === id)
    return found ? { ...found, segments: found.segments.map((s) => ({ ...s })) } : null
  }

  /**
   * Returns only songs eligible for normal gameplay:
   * Must have a valid playable YouTube or MP4/WebM video (never audio-preview-only),
   * and demo records are excluded unless explicitly verified.
   */
  getPlayableForNormalGameplay() {
    return this.records
      .filter((r) => {
        if (!r.videoUrl || r.availabilityStatus === 'unavailable') return false
        if (r.mediaStatus === MEDIA_STATUS.AUDIO_PREVIEW_ONLY || r.mediaStatus === MEDIA_STATUS.NEEDS_MEDIA_CONFIG) {
          return false
        }
        if (r.recordOrigin === RECORD_ORIGINS.DEMO && !r.mediaVerified) return false
        return true
      })
      .map((r) => ({ ...r, segments: r.segments.map((s) => ({ ...s })) }))
  }

  addUserSource(input) {
    const title = String(input?.title || '').trim()
    const videoUrl = String(input?.videoUrl || '').trim()
    const audioPreviewUrl = String(input?.audioPreviewUrl || input?.previewUrl || '').trim()
    if (!title) throw new Error('Title is required.')
    if (!videoUrl && !audioPreviewUrl) {
      throw new Error('A YouTube or direct MP4/WebM URL is required.')
    }

    const sourceType = videoUrl ? (input.videoSourceType || inferVideoSourceType(videoUrl)) : ''
    if (videoUrl && !sourceType) {
      throw new Error('Unsupported media URL. Provide a valid YouTube link or direct .mp4/.webm/.ogg/.mov URL.')
    }
    if (sourceType === VIDEO_SOURCE_TYPES.YOUTUBE && !extractYouTubeId(videoUrl)) {
      throw new Error('Invalid YouTube URL.')
    }

    if (this.#isDuplicateCandidate({ title, artist: input.artist, videoUrl, sourceRefId: input.sourceRefId })) {
      throw new Error('This song or recording URL is already in your Anime Music Quiz catalog.')
    }

    const origin = input.isDemo
      ? RECORD_ORIGINS.DEMO
      : Object.values(RECORD_ORIGINS).includes(input.recordOrigin)
        ? input.recordOrigin
        : RECORD_ORIGINS.USER

    const record = this.#normalize({
      ...input,
      title,
      videoUrl,
      audioPreviewUrl,
      videoSourceType: sourceType,
      recordOrigin: origin,
      mediaVerified: input.isDemo ? Boolean(input.mediaVerified) : Boolean(videoUrl),
      availabilityStatus: input.isDemo && !input.mediaVerified
        ? 'unverified'
        : (videoUrl ? 'available' : 'unavailable'),
      sourceAttribution: input.sourceAttribution || (input.isDemo ? 'Demo record' : 'User-supplied media')
    })

    this.records = [record, ...this.records]
    this.#save()
    return this.getById(record.id)
  }

  updateRecord(id, updates) {
    const idx = this.records.findIndex((r) => r.id === id)
    if (idx === -1) throw new Error(`Record not found: ${id}`)
    const existing = this.records[idx]
    const merged = this.#normalize({
      ...existing,
      ...updates,
      id: existing.id,
      sourceRefId: existing.sourceRefId
    })
    this.records[idx] = merged
    this.#save()
    return this.getById(id)
  }

  updateAvailability(id, status, verified = null) {
    const idx = this.records.findIndex((r) => r.id === id)
    if (idx === -1) return null
    const existing = this.records[idx]
    const nextMediaStatus = status === 'unavailable'
      ? MEDIA_STATUS.UNAVAILABLE
      : existing.videoSourceType === VIDEO_SOURCE_TYPES.YOUTUBE
        ? MEDIA_STATUS.VERIFIED_YOUTUBE
        : existing.videoSourceType === VIDEO_SOURCE_TYPES.MP4
          ? MEDIA_STATUS.VERIFIED_MP4
          : existing.mediaStatus

    const next = {
      ...existing,
      availabilityStatus: status,
      mediaStatus: nextMediaStatus
    }
    if (verified !== null) next.mediaVerified = Boolean(verified)
    this.records[idx] = next
    this.#save()
    return this.getById(id)
  }

  remove(id) {
    const before = this.records.length
    this.records = this.records.filter((r) => r.id !== id)
    if (this.records.length !== before) this.#save()
    return this.records.length !== before
  }

  /**
   * Read-only synchronization with the existing Music-Tournament song library:
   * fetches `/api/quiz/songs` (paginated) and optionally `/api/tournaments/{id}` songs,
   * preserving original records and avoiding duplicates via stable IDs & recording keys.
   */
  async syncFromExistingLibrary({
    fetchImpl = globalThis.fetch,
    includeTournaments = true
  } = {}) {
    if (typeof fetchImpl !== 'function') {
      return { imported: 0, updatedRefs: 0, previewOnlyCount: 0, needsConfigCount: 0, skippedDuplicates: 0 }
    }

    const candidates = []

    // 1. Read-only fetch from Quiz Music Library (/api/quiz/songs)
    try {
      const res = await fetchImpl('/api/quiz/songs?activeOnly=true&size=200', { method: 'GET' })
      if (res.ok) {
        const payload = await res.json()
        const items = Array.isArray(payload?.content) ? payload.content : []
        for (const item of items) {
          const ytUrl = String(item.youtubeUrl || '').trim()
          const ytId = extractYouTubeId(ytUrl)
          const previewUrl = String(item.previewUrl || '').trim()
          candidates.push({
            sourceRefId: `quizSong:${item.id}`,
            title: item.title || '',
            romajiTitle: item.romajiTitle || '',
            animeTitle: item.genre || 'Music Library',
            artist: item.artist || '',
            category: 'OP',
            videoUrl: ytId ? ytUrl : '',
            audioPreviewUrl: previewUrl,
            artworkUrl: item.artworkUrl || '',
            familiarity: item.popularityScore ?? null,
            recordOrigin: RECORD_ORIGINS.IMPORTED_QUIZ,
            sourceAttribution: `Imported from Music Library (/api/quiz/songs #${item.id})`,
            mediaVerified: Boolean(ytId),
            availabilityStatus: ytId ? 'available' : 'unavailable'
          })
        }
      }
    } catch {
      // Allow partial sync if one endpoint is unavailable
    }

    // 2. Read-only fetch from existing Tournaments (/api/tournaments)
    if (includeTournaments) {
      try {
        const tRes = await fetchImpl('/api/tournaments', { method: 'GET' })
        if (tRes.ok) {
          const tournaments = await tRes.json()
          if (Array.isArray(tournaments)) {
            for (const t of tournaments.slice(0, 8)) {
              try {
                const detailRes = await fetchImpl(`/api/tournaments/${t.id}`, { method: 'GET' })
                if (!detailRes.ok) continue
                const detail = await detailRes.json()
                const tSongs = Array.isArray(detail?.songs) ? detail.songs : []
                for (const ts of tSongs) {
                  const link = String(ts.link || '').trim()
                  const rec = recordingKey(link)
                  const ytId = rec?.startsWith('youtube:') ? rec.slice(8) : extractYouTubeId(link)
                  candidates.push({
                    sourceRefId: `tournamentSong:${ts.id}`,
                    title: ts.title || '',
                    animeTitle: detail.name || 'Tournament',
                    artist: ts.artist || '',
                    category: 'OP',
                    videoUrl: ytId ? `https://youtu.be/${ytId}` : '',
                    audioPreviewUrl: '',
                    recordOrigin: RECORD_ORIGINS.IMPORTED_TOURNAMENT,
                    sourceAttribution: `Imported from Tournament "${detail.name}" (#${ts.id})`,
                    mediaVerified: Boolean(ytId),
                    availabilityStatus: ytId ? 'available' : 'unavailable'
                  })
                }
              } catch {
                // Skip unreachable tournament detail
              }
            }
          }
        }
      } catch {
        // Ignore if tournaments endpoint unavailable
      }
    }

    return this.#mergeImportedCandidates(candidates)
  }

  /**
   * Searches existing `/api/search` (YouTube + iTunes/Spotify metadata) so users
   * can add verified YouTube tracks right inside Anime Music Quiz without duplicating MusicManager.
   */
  async searchExistingEndpoint(query, { source = 'youtube', limit = 15, fetchImpl = globalThis.fetch } = {}) {
    const q = String(query || '').trim()
    if (!q || typeof fetchImpl !== 'function') return []
    const res = await fetchImpl(
      `/api/search?q=${encodeURIComponent(q)}&source=${encodeURIComponent(source)}&limit=${limit}`,
      { method: 'GET' }
    )
    if (!res.ok) throw new Error(`Search failed (HTTP ${res.status})`)
    const data = await res.json()
    const results = Array.isArray(data?.results) ? data.results : []

    return results.map((item) => {
      const ytUrl = String(item.youtubeUrl || '').trim()
      const ytId = extractYouTubeId(ytUrl)
      const previewUrl = String(item.previewUrl || '').trim()
      return {
        title: String(item.title || '').trim(),
        artist: String(item.artist || '').trim(),
        animeTitle: String(item.genre || '').trim(),
        artworkUrl: String(item.artwork || '').trim(),
        videoUrl: ytId ? ytUrl : '',
        youtubeId: ytId || '',
        audioPreviewUrl: previewUrl,
        hasYouTubeVideo: Boolean(ytId),
        isPreviewOnly: !ytId && Boolean(previewUrl),
        source: item.source || source
      }
    })
  }

  #mergeImportedCandidates(candidates) {
    let imported = 0
    let previewOnlyCount = 0
    let needsConfigCount = 0
    let skippedDuplicates = 0

    for (const cand of candidates) {
      if (!cand.title) continue
      if (this.#isDuplicateCandidate(cand)) {
        skippedDuplicates += 1
        continue
      }
      const norm = this.#normalize(cand)
      if (norm.mediaStatus === MEDIA_STATUS.AUDIO_PREVIEW_ONLY) previewOnlyCount += 1
      else if (norm.mediaStatus === MEDIA_STATUS.NEEDS_MEDIA_CONFIG) needsConfigCount += 1
      this.records.push(norm)
      imported += 1
    }

    if (imported > 0) this.#save()
    return {
      imported,
      previewOnlyCount,
      needsConfigCount,
      skippedDuplicates
    }
  }

  #isDuplicateCandidate({ title, artist, videoUrl, sourceRefId }) {
    const recKey = videoUrl ? (recordingKey(videoUrl) || videoUrl.trim().toLowerCase()) : ''
    const metaKey = `${normalizeText(title || '')}\0${normalizeText(artist || '')}`

    return this.records.some((r) => {
      if (sourceRefId && r.sourceRefId && r.sourceRefId === sourceRefId) return true
      if (recKey) {
        const existingRec = r.videoUrl ? (recordingKey(r.videoUrl) || r.videoUrl.trim().toLowerCase()) : ''
        if (existingRec && existingRec === recKey) return true
      }
      const existingMeta = `${normalizeText(r.title)}\0${normalizeText(r.artist)}`
      return Boolean(normalizeText(title || '')) && existingMeta === metaKey
    })
  }

  exportJson() {
    return JSON.stringify(this.records, null, 2)
  }

  importJson(jsonTextOrArray) {
    const list = typeof jsonTextOrArray === 'string'
      ? JSON.parse(jsonTextOrArray)
      : jsonTextOrArray
    if (!Array.isArray(list)) throw new Error('Expected an array of song records.')

    let imported = 0
    let skipped = 0
    for (const item of list) {
      if (!item?.title) {
        skipped += 1
        continue
      }
      if (this.#isDuplicateCandidate(item)) {
        skipped += 1
        continue
      }
      this.records.push(this.#normalize(item))
      imported += 1
    }
    if (imported > 0) this.#save()
    return { imported, skipped }
  }
}

function normalizeSegments(rawSegments, fallbackStart, fallbackDuration, fallbackSection) {
  if (Array.isArray(rawSegments) && rawSegments.length > 0) {
    const cleaned = rawSegments
      .map((seg, idx) => ({
        start: Math.max(0, Number(seg.start ?? seg.clipStart) || 0),
        duration: Math.max(2, Math.min(60, Number(seg.duration ?? seg.clipDuration) || 10)),
        label: String(seg.label || seg.section || (idx === 0 ? MUSICAL_SECTIONS.CHORUS : `Segment ${idx + 1}`))
      }))
      .filter((s) => s.duration >= 2)
    if (cleaned.length > 0) return cleaned
  }
  return [
    {
      start: Math.max(0, Number(fallbackStart) || 0),
      duration: Math.max(2, Math.min(60, Number(fallbackDuration) || 20)),
      label: fallbackSection || MUSICAL_SECTIONS.CHORUS
    }
  ]
}

function clamp100(n) {
  return Math.max(0, Math.min(100, Number(n) || 0))
}
