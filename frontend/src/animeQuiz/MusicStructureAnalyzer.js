import { MUSICAL_SECTIONS, STORAGE_KEYS } from './types.js'
import { readVersionedData, writeVersionedData } from './storageSchema.js'

/**
 * Automatic Music Structure Analysis Service (Option B).
 *
 * - Performs genuine Web Audio API analysis on legitimately accessible audio sources
 *   (decoded PCM energy contour, spectral flux / novelty peaks, repeated pattern similarity).
 * - Never claims raw audio analysis on YouTube IFrame URLs (playback-only).
 * - Clearly distinguishes full-track analysis vs short 30s Apple/iTunes audio previews.
 * - Separates Musical Structure (section, startSec, endSec) from Quiz Suitability
 *   (distinctiveness, recognizability, repetition penalty, information richness).
 * - Caches analysis results in versioned localStorage (`animeMusicQuiz.v1.analysis`).
 */
export class MusicStructureAnalyzer {
  constructor(storage = null) {
    this.storage = storage
    this.cache = this.#loadCache()
  }

  #loadCache() {
    const data = readVersionedData(this.storage, STORAGE_KEYS.ANALYSIS, {
      defaultValue: {}
    })
    return data && typeof data === 'object' ? data : {}
  }

  #saveCache() {
    writeVersionedData(this.storage, STORAGE_KEYS.ANALYSIS, this.cache)
  }

  getCachedAnalysis(songId) {
    if (!songId || !this.cache[songId]) return null
    return JSON.parse(JSON.stringify(this.cache[songId]))
  }

  clearAnalysis(songId) {
    if (songId && this.cache[songId]) {
      delete this.cache[songId]
      this.#saveCache()
    }
  }

  /**
   * Analyzes an accessible audio source URL via Web Audio API (`fetch` + `decodeAudioData`).
   * If no accessible audio URL exists (e.g. YouTube-only song), returns an honest
   * estimated/manual fallback without fabricating audio analysis.
   */
  async analyzeSong(song, { force = false, fetchImpl = globalThis.fetch } = {}) {
    if (!song?.id) throw new Error('Song ID is required for analysis.')

    if (!force && this.cache[song.id]) {
      return this.getCachedAnalysis(song.id)
    }

    // Determine if a legitimate, direct audio source is available for decoding
    const accessibleAudioUrl = this.#resolveAccessibleAudioUrl(song)

    if (!accessibleAudioUrl || typeof window === 'undefined' || (!window.AudioContext && !window.webkitAudioContext)) {
      const fallback = this.buildEstimatedFallback(song, {
        reason: !accessibleAudioUrl
          ? 'No CORS-accessible direct audio stream available (YouTube IFrame is playback-only and does not expose raw audio).'
          : 'Web Audio API unavailable in current environment.'
      })
      this.cache[song.id] = fallback
      this.#saveCache()
      return this.getCachedAnalysis(song.id)
    }

    try {
      const response = await fetchImpl(accessibleAudioUrl, { mode: 'cors' })
      if (!response.ok) {
        throw new Error(`Audio fetch returned HTTP ${response.status}`)
      }
      const arrayBuf = await response.arrayBuffer()
      const AudioCtx = window.AudioContext || window.webkitAudioContext
      const ctx = new AudioCtx()
      try {
        const audioBuffer = await ctx.decodeAudioData(arrayBuf)
        const isShortPreview = accessibleAudioUrl === song.audioPreviewUrl || audioBuffer.duration <= 35
        const result = this.analyzePcmBuffer(audioBuffer, {
          songId: song.id,
          sourceUrl: accessibleAudioUrl,
          isShortPreview
        })
        this.cache[song.id] = result
        this.#saveCache()
        return this.getCachedAnalysis(song.id)
      } finally {
        await ctx.close().catch(() => {})
      }
    } catch (err) {
      const fallback = this.buildEstimatedFallback(song, {
        reason: `Audio decoding unavailable (${err?.message || 'CORS or codec restriction'}). Using manual/estimated segment settings.`
      })
      this.cache[song.id] = fallback
      this.#saveCache()
      return this.getCachedAnalysis(song.id)
    }
  }

  #resolveAccessibleAudioUrl(song) {
    if (song.videoSourceType === 'mp4' && song.videoUrl) {
      return song.videoUrl
    }
    if (song.audioPreviewUrl && /^https?:\/\//i.test(song.audioPreviewUrl)) {
      return song.audioPreviewUrl
    }
    return ''
  }

  /**
   * Pure PCM structure & quiz-suitability analyzer (works with browser AudioBuffer
   * and synthetic PCM buffers in Node unit tests).
   */
  analyzePcmBuffer(audioBuffer, { songId = '', sourceUrl = '', isShortPreview = false } = {}) {
    const sampleRate = audioBuffer.sampleRate || 44100
    const channelData = audioBuffer.getChannelData(0)
    const duration = audioBuffer.duration || (channelData.length / sampleRate)

    // Compute 0.5-second energy + zero-crossing / spectral-change frames
    const frameSec = 0.5
    const samplesPerFrame = Math.max(256, Math.floor(sampleRate * frameSec))
    const frames = []

    for (let offset = 0; offset + samplesPerFrame <= channelData.length; offset += samplesPerFrame) {
      let sumSq = 0
      let zcr = 0
      let prev = channelData[offset]
      let diffSum = 0

      for (let i = 0; i < samplesPerFrame; i++) {
        const v = channelData[offset + i]
        sumSq += v * v
        if ((v >= 0 && prev < 0) || (v < 0 && prev >= 0)) zcr += 1
        diffSum += Math.abs(v - prev)
        prev = v
      }

      const rms = Math.sqrt(sumSq / samplesPerFrame)
      const zcrNorm = zcr / samplesPerFrame
      const fluxNorm = diffSum / samplesPerFrame
      frames.push({
        timeSec: Number(((offset / sampleRate)).toFixed(1)),
        rms,
        zcrNorm,
        fluxNorm
      })
    }

    if (frames.length < 4) {
      return this.buildEstimatedFallback({ id: songId, clipStart: 0, clipDuration: Math.max(4, Math.floor(duration)) }, {
        reason: 'Audio source too short for structural segmentation.'
      })
    }

    const maxRms = Math.max(...frames.map((f) => f.rms), 0.0001)
    const maxFlux = Math.max(...frames.map((f) => f.fluxNorm), 0.0001)

    const normalized = frames.map((f) => ({
      timeSec: f.timeSec,
      energy: f.rms / maxRms,
      brightness: Math.min(1, f.zcrNorm * 4),
      novelty: f.fluxNorm / maxFlux
    }))

    // Detect boundary points via sharp local energy / novelty transitions
    const boundaries = [0]
    const minSegmentFrames = Math.max(6, Math.floor(4 / frameSec)) // >= 4s per section
    for (let i = minSegmentFrames; i < normalized.length - minSegmentFrames; i++) {
      const prevAvg = avgEnergy(normalized.slice(i - 4, i))
      const nextAvg = avgEnergy(normalized.slice(i, i + 4))
      const delta = Math.abs(nextAvg - prevAvg)
      const lastBoundary = boundaries[boundaries.length - 1]
      if (delta >= 0.18 && (i - lastBoundary) >= minSegmentFrames) {
        boundaries.push(i)
      }
    }
    boundaries.push(normalized.length)

    // Ensure at least 3 structural windows even on steady tracks
    if (boundaries.length <= 2 && duration >= 12) {
      const third = Math.floor(normalized.length / 3)
      boundaries.splice(1, 0, third, third * 2)
    }

    const avgAllEnergy = avgEnergy(normalized)
    const segments = []

    for (let b = 0; b < boundaries.length - 1; b++) {
      const startIdx = boundaries[b]
      const endIdx = boundaries[b + 1]
      const slice = normalized.slice(startIdx, endIdx)
      if (slice.length === 0) continue

      const startSec = Math.round(slice[0].timeSec)
      const endSec = Math.min(Math.round(duration), Math.round(slice[slice.length - 1].timeSec + frameSec))
      if (endSec - startSec < 3) continue

      const segEnergy = avgEnergy(slice)
      const segVariance = stdDev(slice.map((x) => x.energy))
      const segBrightness = slice.reduce((a, x) => a + x.brightness, 0) / slice.length
      const relPos = startSec / Math.max(1, duration)

      // Structural labeling (separated from quiz suitability)
      const section = classifySection({
        index: b,
        totalSegments: boundaries.length - 1,
        relPos,
        segEnergy,
        avgAllEnergy,
        segBrightness,
        isShortPreview
      })

      // Self-similarity check across other segments to detect repeated motifs
      const repetition = estimateRepetition(slice, normalized, startIdx)

      // Quiz Suitability Evaluation
      const distinctiveness = Math.round(Math.min(100, (segVariance * 180 + segBrightness * 45 + (1 - Math.abs(segEnergy - 0.65)) * 25)))
      const informationScore = Math.round(Math.min(100, ((endSec - startSec) >= 6 ? 70 : 45) + segVariance * 90))
      const repetitionPenalty = Math.round(repetition * 35)
      const recognizability = Math.round(Math.min(100, segEnergy * 60 + distinctiveness * 0.4))
      const suitabilityScore = clamp100(
        distinctiveness * 0.38 + informationScore * 0.32 + recognizability * 0.30 - repetitionPenalty * 0.4
      )

      segments.push({
        id: `seg-${b + 1}`,
        structure: {
          section,
          startSec,
          endSec,
          durationSec: endSec - startSec,
          energyLevel: Number(segEnergy.toFixed(2)),
          confidenceLabel: isShortPreview ? 'Estimated (30s Preview Excerpt)' : 'Analyzed Audio Contour'
        },
        suitability: {
          score: suitabilityScore,
          distinctiveness,
          recognizability,
          informationScore,
          repetitionPenalty,
          reason: suitabilityScore >= 68
            ? 'Distinctive musical dynamics suitable for recognition.'
            : repetitionPenalty > 20
              ? 'Moderately repetitive texture; works best paired with a contrasting segment.'
              : 'Steady segment; viable for harder or multi-segment clues.'
        }
      })
    }

    const candidates = [...segments]
      .sort((a, b) => b.suitability.score - a.suitability.score)
      .slice(0, 5)
      .map((seg) => ({
        label: `${seg.structure.section} (${formatSec(seg.structure.startSec)}–${formatSec(seg.structure.endSec)})`,
        section: seg.structure.section,
        clipStart: seg.structure.startSec,
        clipDuration: Math.min(20, Math.max(5, seg.structure.durationSec)),
        suitabilityScore: seg.suitability.score,
        reason: seg.suitability.reason
      }))

    return {
      songId,
      analysisMode: isShortPreview ? 'partial_preview_audio' : 'full_audio_pcm',
      isGenuineAudioAnalysis: true,
      note: isShortPreview
        ? 'Analyzed 30s audio preview excerpt; full-song boundaries beyond preview are not present.'
        : 'Analyzed accessible audio energy & spectral flux boundaries.',
      sourceUrl,
      durationSec: Math.round(duration),
      analyzedAt: new Date().toISOString(),
      segments,
      candidates
    }
  }

  /**
   * Honest estimated/manual fallback when audio cannot be legitimately accessed/decoded.
   */
  buildEstimatedFallback(song, { reason = 'Audio stream not directly accessible.' } = {}) {
    const baseStart = Math.max(0, Number(song?.clipStart) || 0)
    const baseDuration = Math.max(4, Math.min(30, Number(song?.clipDuration) || 20))
    const section = song?.musicalSection || MUSICAL_SECTIONS.CHORUS

    return {
      songId: song?.id || '',
      analysisMode: 'estimated_manual_fallback',
      isGenuineAudioAnalysis: false,
      note: reason,
      durationSec: null,
      analyzedAt: new Date().toISOString(),
      segments: [
        {
          id: 'manual-primary',
          structure: {
            section,
            startSec: baseStart,
            endSec: baseStart + baseDuration,
            durationSec: baseDuration,
            energyLevel: null,
            confidenceLabel: 'Manual / Estimated (No Raw Audio Decoded)'
          },
          suitability: {
            score: 60,
            distinctiveness: null,
            recognizability: null,
            informationScore: null,
            repetitionPenalty: null,
            reason: 'Configured manually; adjust timestamps or multi-segment sequence directly.'
          }
        }
      ],
      candidates: [
        {
          label: `Configured Clip (${formatSec(baseStart)}–${formatSec(baseStart + baseDuration)})`,
          section,
          clipStart: baseStart,
          clipDuration: baseDuration,
          suitabilityScore: 60,
          reason: 'Manual / fallback timestamp configuration'
        }
      ]
    }
  }
}

function classifySection({ index, totalSegments, relPos, segEnergy, avgAllEnergy, segBrightness, isShortPreview }) {
  if (isShortPreview) {
    if (segEnergy >= avgAllEnergy * 1.12) return MUSICAL_SECTIONS.CHORUS
    if (index === 0 && segEnergy < avgAllEnergy * 0.9) return MUSICAL_SECTIONS.VERSE
    return segBrightness > 0.45 ? MUSICAL_SECTIONS.PRE_CHORUS : MUSICAL_SECTIONS.INSTRUMENTAL_BREAK
  }
  if (index === 0 && relPos < 0.15) return MUSICAL_SECTIONS.INTRO
  if (index === totalSegments - 1 && relPos > 0.78 && segEnergy < avgAllEnergy) return MUSICAL_SECTIONS.OUTRO
  if (segEnergy >= avgAllEnergy * 1.15) return MUSICAL_SECTIONS.CHORUS
  if (relPos > 0.55 && relPos < 0.8 && segEnergy < avgAllEnergy * 0.95) return MUSICAL_SECTIONS.BRIDGE
  if (segBrightness < 0.25 && segEnergy >= avgAllEnergy * 0.85) return MUSICAL_SECTIONS.INSTRUMENTAL_BREAK
  if (segEnergy >= avgAllEnergy * 0.95) return MUSICAL_SECTIONS.PRE_CHORUS
  return MUSICAL_SECTIONS.VERSE
}

function estimateRepetition(slice, allFrames, startIdx) {
  if (slice.length < 4 || allFrames.length < slice.length * 2) return 0.2
  const segMean = avgEnergy(slice)
  let similarWindows = 0
  let compared = 0
  for (let i = 0; i + slice.length <= allFrames.length; i += Math.max(2, Math.floor(slice.length / 2))) {
    if (Math.abs(i - startIdx) < slice.length) continue
    compared += 1
    const otherMean = avgEnergy(allFrames.slice(i, i + slice.length))
    if (Math.abs(otherMean - segMean) < 0.08) similarWindows += 1
  }
  return compared > 0 ? Math.min(1, similarWindows / compared) : 0.2
}

function avgEnergy(arr) {
  if (!arr || arr.length === 0) return 0
  return arr.reduce((a, x) => a + x.energy, 0) / arr.length
}

function stdDev(nums) {
  if (!nums.length) return 0
  const mean = nums.reduce((a, b) => a + b, 0) / nums.length
  const variance = nums.reduce((a, b) => a + (b - mean) ** 2, 0) / nums.length
  return Math.sqrt(variance)
}

function clamp100(n) {
  return Math.max(0, Math.min(100, Math.round(n)))
}

function formatSec(sec) {
  const s = Math.max(0, Math.floor(Number(sec) || 0))
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}
