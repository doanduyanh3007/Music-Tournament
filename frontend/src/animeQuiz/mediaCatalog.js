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
 * Song Catalog, Existing Music Library Integration, and YouTube Discovery Service.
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

    const hasCustomClipConfig = raw.hasCustomClipConfig !== undefined
      ? Boolean(raw.hasCustomClipConfig)
      : (primary.start > 0 || segments.length > 1)

    const hasCustomClipDuration = raw.hasCustomClipDuration !== undefined
      ? Boolean(raw.hasCustomClipDuration)
      : (raw.clipDuration !== undefined && raw.clipDuration !== null && Number(raw.clipDuration) !== 30 && Number(raw.clipDuration) !== 20)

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
      hasCustomClipConfig,
      hasCustomClipDuration,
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

  /**
   * Confirms a user-selected YouTube video candidate for an existing song record
   * (e.g. imported/preview-only song) without altering original backend records.
   */
  confirmYouTubeSource(id, { videoUrl, artworkUrl = '', attribution = '' }) {
    const ytId = extractYouTubeId(videoUrl)
    if (!ytId) throw new Error('A valid YouTube video URL is required to confirm playback.')
    const existing = this.getById(id)
    if (!existing) throw new Error(`Record not found: ${id}`)

    return this.updateRecord(id, {
      videoUrl: `https://youtu.be/${ytId}`,
      videoSourceType: VIDEO_SOURCE_TYPES.YOUTUBE,
      artworkUrl: artworkUrl || existing.artworkUrl || `https://img.youtube.com/vi/${ytId}/hqdefault.jpg`,
      mediaStatus: MEDIA_STATUS.VERIFIED_YOUTUBE,
      mediaVerified: true,
      availabilityStatus: 'available',
      sourceAttribution: attribution || `${existing.sourceAttribution} · Confirmed YouTube (${ytId})`
    })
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

  async syncFromExistingLibrary({
    fetchImpl = globalThis.fetch,
    includeTournaments = true
  } = {}) {
    if (typeof fetchImpl !== 'function') {
      return { imported: 0, previewOnlyCount: 0, needsConfigCount: 0, skippedDuplicates: 0 }
    }

    const candidates = []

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
            artworkUrl: item.artworkUrl || (ytId ? `https://img.youtube.com/vi/${ytId}/hqdefault.jpg` : ''),
            clipDuration: 30,
            familiarity: item.popularityScore ?? null,
            recordOrigin: RECORD_ORIGINS.IMPORTED_QUIZ,
            sourceAttribution: `Imported from Music Library (/api/quiz/songs #${item.id})`,
            mediaVerified: Boolean(ytId),
            availabilityStatus: ytId ? 'available' : 'unavailable'
          })
        }
      }
    } catch {}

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
                    artworkUrl: ytId ? `https://img.youtube.com/vi/${ytId}/hqdefault.jpg` : '',
                    clipDuration: 30,
                    recordOrigin: RECORD_ORIGINS.IMPORTED_TOURNAMENT,
                    sourceAttribution: `Imported from Tournament "${detail.name}" (#${ts.id})`,
                    mediaVerified: Boolean(ytId),
                    availabilityStatus: ytId ? 'available' : 'unavailable'
                  })
                }
              } catch {}
            }
          }
        }
      } catch {}
    }

    return this.importCandidatesBatch(candidates)
  }

  /**
   * Searches existing `/api/search` (YouTube + Spotify/iTunes metadata) with full thumbnail & status metadata.
   */
  async searchExistingEndpoint(query, { source = 'all', limit = 15, fetchImpl = globalThis.fetch } = {}) {
    const q = String(query || '').trim()
    if (!q || typeof fetchImpl !== 'function') return { results: [], suggestions: [] }

    const res = await fetchImpl(
      `/api/search?q=${encodeURIComponent(q)}&source=${encodeURIComponent(source)}&limit=${limit}`,
      { method: 'GET' }
    )
    if (!res.ok) throw new Error(`Search failed (HTTP ${res.status})`)
    const data = await res.json()
    const rawResults = Array.isArray(data?.results) ? data.results : []

    const results = rawResults.map((item) => {
      const ytUrl = String(item.youtubeUrl || '').trim()
      const ytId = extractYouTubeId(ytUrl)
      const previewUrl = String(item.previewUrl || '').trim()
      const artwork = String(item.artwork || '').trim() || (ytId ? `https://img.youtube.com/vi/${ytId}/hqdefault.jpg` : '')
      return {
        title: String(item.title || '').trim(),
        artist: String(item.artist || '').trim(),
        animeTitle: String(item.genre || '').trim(),
        artworkUrl: artwork,
        videoUrl: ytId ? `https://youtu.be/${ytId}` : '',
        youtubeId: ytId || '',
        audioPreviewUrl: previewUrl,
        spotifyUrl: String(item.spotifyUrl || '').trim(),
        source: item.source || source,
        hasYouTubeVideo: Boolean(ytId),
        isPreviewOnly: !ytId && Boolean(previewUrl),
        needsMediaConfig: !ytId && !previewUrl,
        playableForQuiz: Boolean(ytId)
      }
    })

    return {
      results,
      suggestions: Array.isArray(data?.suggestions) ? data.suggestions : []
    }
  }

  /**
   * Uses `/api/search?source=youtube` to discover candidate YouTube videos for a song
   * and scores them against title, artist, anime, and official-upload signals while flagging
   * covers, remixes, nightcore, or live versions so the user can confirm accurately.
   */
  async discoverYouTubeCandidates(song, { limit = 6, fetchImpl = globalThis.fetch } = {}) {
    const queryParts = [song?.title, song?.artist, song?.animeTitle && song.animeTitle !== 'Music Library' ? song.animeTitle : '', 'official']
      .filter(Boolean)
      .join(' ')
    if (!queryParts.trim()) return []

    const { results } = await this.searchExistingEndpoint(queryParts, {
      source: 'youtube',
      limit,
      fetchImpl
    })

    const targetTitle = normalizeText(song?.title || '')
    const targetArtist = normalizeText(song?.artist || '')
    const targetAnime = normalizeText(song?.animeTitle || '')

    return results
      .filter((r) => Boolean(r.youtubeId))
      .map((cand) => {
        const candTitle = normalizeText(cand.title)
        const candArtist = normalizeText(cand.artist)
        let matchScore = 0
        const warnings = []

        if (targetTitle && (candTitle.includes(targetTitle) || targetTitle.includes(candTitle))) {
          matchScore += 45
        } else {
          // Token overlap
          const tokens = targetTitle.split(' ').filter((w) => w.length > 2)
          const hits = tokens.filter((w) => candTitle.includes(w)).length
          if (tokens.length > 0) matchScore += Math.round((hits / tokens.length) * 35)
        }

        if (targetArtist && (candArtist.includes(targetArtist) || candTitle.includes(targetArtist))) {
          matchScore += 25
        }
        if (targetAnime && targetAnime !== 'music library' && candTitle.includes(targetAnime)) {
          matchScore += 15
        }

        if (/\b(official|music video|mv|creditless|opening|ending|op|ed|theme)\b/i.test(cand.title) || /official|vevo|topic/i.test(cand.artist)) {
          matchScore += 15
        }

        if (/\b(cover|remix|nightcore|8d|slowed|reverb|karaoke|piano|guitar|live)\b/i.test(cand.title)) {
          matchScore -= 30
          warnings.push('May be a cover, remix, or alternate version')
        }

        return {
          ...cand,
          matchScore: clamp100(matchScore),
          warnings
        }
      })
      .sort((a, b) => b.matchScore - a.matchScore)
  }

  importCandidatesBatch(candidates) {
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
      if (!item?.title || this.#isDuplicateCandidate(item)) {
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
        duration: Math.max(2, Math.min(120, Number(seg.duration ?? seg.clipDuration) || 30)),
        label: String(seg.label || seg.section || (idx === 0 ? MUSICAL_SECTIONS.CHORUS : `Segment ${idx + 1}`))
      }))
      .filter((s) => s.duration >= 2)
    if (cleaned.length > 0) return cleaned
  }
  return [
    {
      start: Math.max(0, Number(fallbackStart) || 0),
      duration: Math.max(2, Math.min(120, Number(fallbackDuration) || 30)),
      label: fallbackSection || MUSICAL_SECTIONS.CHORUS
    }
  ]
}

function clamp100(n) {
  return Math.max(0, Math.min(100, Number(n) || 0))
}
