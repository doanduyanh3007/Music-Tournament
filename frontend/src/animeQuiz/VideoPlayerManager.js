import { PLAYER_STATES, STORAGE_KEYS, VIDEO_SOURCE_TYPES } from './types.js'
import { readVersionedData, writeVersionedData } from './storageSchema.js'

const DEFAULT_VOLUME = 35
let ytApiPromise = null

export function extractYouTubeId(url) {
  const value = String(url || '').trim()
  if (!value) return ''
  const match = value.match(/(?:youtube\.com\/(?:watch\?v=|embed\/|shorts\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/)
  return match ? match[1] : ''
}

export function inferVideoSourceType(url) {
  const value = String(url || '').trim()
  if (/youtube\.com|youtu\.be/i.test(value)) return VIDEO_SOURCE_TYPES.YOUTUBE
  if (/\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(value) || value.startsWith('blob:') || value.startsWith('data:video/')) {
    return VIDEO_SOURCE_TYPES.MP4
  }
  return ''
}

function loadYouTubeIframeApi() {
  if (typeof window === 'undefined') return Promise.reject(new Error('Browser window unavailable'))
  if (window.YT && window.YT.Player) return Promise.resolve(window.YT)
  if (ytApiPromise) return ytApiPromise

  ytApiPromise = new Promise((resolve, reject) => {
    const timeout = setTimeout(() => {
      ytApiPromise = null
      reject(new Error('YouTube IFrame API load timeout'))
    }, 8000)

    const prevReady = window.onYouTubeIframeAPIReady
    window.onYouTubeIframeAPIReady = () => {
      clearTimeout(timeout)
      if (typeof prevReady === 'function') prevReady()
      resolve(window.YT)
    }

    if (!document.querySelector('script[src*="youtube.com/iframe_api"]')) {
      const tag = document.createElement('script')
      tag.src = 'https://www.youtube.com/iframe_api'
      tag.async = true
      tag.onerror = () => {
        clearTimeout(timeout)
        ytApiPromise = null
        reject(new Error('Failed to load YouTube IFrame API'))
      }
      document.head.appendChild(tag)
    }
  })

  return ytApiPromise
}

/**
 * Reliable single-active-player video manager for Anime Music Quiz.
 *
 * Fixes in Hotfix:
 * - Default playback volume set to 35% and persisted in `animeMusicQuiz.v1.settings`
 *   across question transitions and sessions for both YouTube and MP4/WebM.
 * - True `resume()` tracking remaining segment duration so pause/resume stays synced.
 * - Minimizes YouTube answer leakage (`controls: 0`, `iv_load_policy: 3`, `fs: 0`, `disablekb: 1`, `rel: 0`).
 * - Prevents old playback callbacks from affecting subsequent questions via `currentMountId`.
 */
export class VideoPlayerManager {
  constructor(storage = null) {
    this.storage = storage
    const savedPrefs = readVersionedData(this.storage, STORAGE_KEYS.SETTINGS, {
      defaultValue: { volume: DEFAULT_VOLUME, muted: false }
    })

    this.ytPlayer = null
    this.videoEl = null
    this.clipStopTimer = null
    this.transitionTimer = null
    this.loadTimeoutTimer = null
    this.currentMountId = 0
    this.preloadedNext = null
    this.listeners = new Set()
    this.activeSegments = []
    this.activeSegmentIndex = 0
    this.segmentStartedAtMs = 0
    this.remainingSegmentMs = 0
    this.onAllSegmentsEnd = null
    this.state = {
      status: PLAYER_STATES.IDLE,
      sourceType: '',
      url: '',
      errorMessage: '',
      clipStart: 0,
      clipDuration: 30,
      segments: [],
      currentSegmentIndex: 0,
      currentSegmentLabel: '',
      volume: typeof savedPrefs?.volume === 'number' ? clampVol(savedPrefs.volume) : DEFAULT_VOLUME,
      muted: Boolean(savedPrefs?.muted)
    }
  }

  #saveAudioPrefs() {
    writeVersionedData(this.storage, STORAGE_KEYS.SETTINGS, {
      volume: this.state.volume,
      muted: this.state.muted
    })
  }

  subscribe(fn) {
    this.listeners.add(fn)
    fn({ ...this.state })
    return () => this.listeners.delete(fn)
  }

  getState() {
    return { ...this.state, segments: [...(this.state.segments || [])] }
  }

  #emit() {
    const snapshot = this.getState()
    this.listeners.forEach((fn) => fn(snapshot))
  }

  #setState(patch) {
    this.state = { ...this.state, ...patch }
    this.#emit()
  }

  preloadNextMetadata(nextItem) {
    if (!nextItem || !nextItem.videoUrl) {
      this.preloadedNext = null
      return null
    }
    const sourceType = nextItem.videoSourceType || inferVideoSourceType(nextItem.videoUrl)
    const ytId = sourceType === VIDEO_SOURCE_TYPES.YOUTUBE ? extractYouTubeId(nextItem.videoUrl) : ''
    this.preloadedNext = {
      id: nextItem.id || null,
      sourceType,
      youtubeId: ytId || null,
      clipStart: Math.max(0, Number(nextItem.clipStart) || 0),
      clipDuration: Math.max(2, Number(nextItem.clipDuration) || 30),
      segmentCount: Array.isArray(nextItem.segments) ? nextItem.segments.length : 1
    }
    return { ...this.preloadedNext }
  }

  cleanup() {
    this.currentMountId += 1
    if (this.clipStopTimer) {
      clearTimeout(this.clipStopTimer)
      this.clipStopTimer = null
    }
    if (this.transitionTimer) {
      clearTimeout(this.transitionTimer)
      this.transitionTimer = null
    }
    if (this.loadTimeoutTimer) {
      clearTimeout(this.loadTimeoutTimer)
      this.loadTimeoutTimer = null
    }
    if (this.ytPlayer) {
      try {
        this.ytPlayer.stopVideo?.()
        this.ytPlayer.destroy?.()
      } catch {}
      this.ytPlayer = null
    }
    if (this.videoEl) {
      try {
        this.videoEl.onloadedmetadata = null
        this.videoEl.onerror = null
        this.videoEl.pause()
        this.videoEl.removeAttribute('src')
        this.videoEl.load()
      } catch {}
      this.videoEl = null
    }
    this.activeSegments = []
    this.activeSegmentIndex = 0
    this.remainingSegmentMs = 0
    this.onAllSegmentsEnd = null
    this.#setState({
      status: PLAYER_STATES.IDLE,
      errorMessage: '',
      url: '',
      sourceType: '',
      segments: [],
      currentSegmentIndex: 0,
      currentSegmentLabel: ''
    })
  }

  async loadAndPlay({
    containerEl = null,
    videoEl = null,
    url = '',
    sourceType = '',
    clipStart = 0,
    clipDuration = 30,
    segments = null,
    availabilityStatus = 'available',
    onSegmentEnd = null,
    onReady = null
  }) {
    this.cleanup()
    const mountId = this.currentMountId
    const trimmedUrl = String(url || '').trim()
    const resolvedType = sourceType || inferVideoSourceType(trimmedUrl)

    const resolvedSegments = Array.isArray(segments) && segments.length > 0
      ? segments.map((s, idx) => ({
          start: Math.max(0, Number(s.start) || 0),
          duration: Math.max(2, Number(s.duration) || 10),
          label: String(s.label || `Segment ${idx + 1}`)
        }))
      : [{
          start: Math.max(0, Number(clipStart) || 0),
          duration: Math.max(2, Number(clipDuration) || 30),
          label: 'Clip'
        }]

    const first = resolvedSegments[0]
    this.activeSegments = resolvedSegments
    this.activeSegmentIndex = 0
    this.onAllSegmentsEnd = onSegmentEnd

    if (!trimmedUrl || availabilityStatus === 'unavailable') {
      this.#setState({
        status: PLAYER_STATES.UNAVAILABLE,
        sourceType: resolvedType,
        url: trimmedUrl,
        clipStart: first.start,
        clipDuration: first.duration,
        segments: resolvedSegments,
        currentSegmentIndex: 0,
        currentSegmentLabel: first.label,
        errorMessage: 'No verified playable video source is available for this question.'
      })
      return
    }

    if (!resolvedType) {
      this.#setState({
        status: PLAYER_STATES.ERROR,
        sourceType: '',
        url: trimmedUrl,
        clipStart: first.start,
        clipDuration: first.duration,
        segments: resolvedSegments,
        errorMessage: 'Unsupported video URL. Provide an authorized YouTube URL or direct MP4/WebM source.'
      })
      return
    }

    this.#setState({
      status: PLAYER_STATES.LOADING,
      sourceType: resolvedType,
      url: trimmedUrl,
      clipStart: first.start,
      clipDuration: first.duration,
      segments: resolvedSegments,
      currentSegmentIndex: 0,
      currentSegmentLabel: first.label,
      errorMessage: ''
    })

    if (resolvedType === VIDEO_SOURCE_TYPES.YOUTUBE) {
      const videoId = extractYouTubeId(trimmedUrl)
      if (!videoId) {
        this.#setState({
          status: PLAYER_STATES.ERROR,
          errorMessage: 'Invalid YouTube URL (could not extract 11-character video ID).'
        })
        return
      }
      await this.#mountYouTube({ mountId, containerEl, videoId, firstSegment: first, onReady })
    } else {
      this.#mountHtml5Video({ mountId, videoEl, url: trimmedUrl, firstSegment: first, onReady })
    }
  }

  async #mountYouTube({ mountId, containerEl, videoId, firstSegment, onReady }) {
    if (!containerEl) {
      this.#setState({
        status: PLAYER_STATES.ERROR,
        errorMessage: 'YouTube player mount container is missing.'
      })
      return
    }

    this.loadTimeoutTimer = setTimeout(() => {
      if (this.currentMountId === mountId && this.state.status === PLAYER_STATES.LOADING) {
        this.#setState({
          status: PLAYER_STATES.UNAVAILABLE,
          errorMessage: 'YouTube video timed out or embedding is blocked.'
        })
      }
    }, 9000)

    try {
      const YT = await loadYouTubeIframeApi()
      if (this.currentMountId !== mountId) return

      containerEl.innerHTML = ''
      const hostDiv = document.createElement('div')
      containerEl.appendChild(hostDiv)

      this.ytPlayer = new YT.Player(hostDiv, {
        width: '100%',
        height: '100%',
        videoId,
        playerVars: {
          autoplay: 1,
          controls: 0,
          disablekb: 1,
          modestbranding: 1,
          rel: 0,
          iv_load_policy: 3,
          fs: 0,
          playsinline: 1,
          start: Math.floor(firstSegment.start),
          origin: typeof window !== 'undefined' ? window.location.origin : ''
        },
        events: {
          onReady: (ev) => {
            if (this.currentMountId !== mountId) return
            clearTimeout(this.loadTimeoutTimer)
            this.#applyVolumeToYouTube(ev.target)
            this.#playSegmentAt(mountId, 0)
            onReady?.()
          },
          onStateChange: (ev) => {
            if (this.currentMountId !== mountId) return
            if (ev.data === YT.PlayerState.PLAYING) {
              clearTimeout(this.loadTimeoutTimer)
              this.#applyVolumeToYouTube(ev.target)
              if (this.state.status === PLAYER_STATES.LOADING || this.state.status === PLAYER_STATES.TRANSITIONING) {
                this.#setState({ status: PLAYER_STATES.PLAYING })
              }
            } else if (ev.data === YT.PlayerState.ENDED) {
              this.#advanceOrFinish(mountId)
            }
          },
          onError: (ev) => {
            if (this.currentMountId !== mountId) return
            clearTimeout(this.loadTimeoutTimer)
            const code = ev?.data
            const isUnavailable = code === 100 || code === 101 || code === 150
            const reason = code === 100
              ? 'YouTube video is private or has been removed (Error 100).'
              : (code === 101 || code === 150)
                ? `YouTube owner disabled embedded playback (Error ${code}).`
                : `YouTube playback error (Error ${code}).`
            this.#setState({
              status: isUnavailable ? PLAYER_STATES.UNAVAILABLE : PLAYER_STATES.ERROR,
              errorMessage: reason
            })
          }
        }
      })
    } catch (err) {
      if (this.currentMountId !== mountId) return
      clearTimeout(this.loadTimeoutTimer)
      this.#setState({
        status: PLAYER_STATES.UNAVAILABLE,
        errorMessage: err?.message || 'Unable to initialize YouTube IFrame player.'
      })
    }
  }

  #applyVolumeToYouTube(target) {
    if (!target) return
    try {
      if (this.state.muted || this.state.volume === 0) {
        target.mute?.()
        target.setVolume?.(0)
      } else {
        target.unMute?.()
        target.setVolume?.(this.state.volume)
      }
    } catch {}
  }

  #mountHtml5Video({ mountId, videoEl, url, firstSegment, onReady }) {
    if (!videoEl) {
      this.#setState({
        status: PLAYER_STATES.ERROR,
        errorMessage: 'HTML5 video element is not mounted.'
      })
      return
    }

    this.videoEl = videoEl
    videoEl.src = url
    videoEl.muted = this.state.muted
    videoEl.volume = this.state.muted ? 0 : this.state.volume / 100

    videoEl.onloadedmetadata = () => {
      if (this.currentMountId !== mountId) return
      clearTimeout(this.loadTimeoutTimer)
      this.#playSegmentAt(mountId, 0)
      onReady?.()
    }

    videoEl.onerror = () => {
      if (this.currentMountId !== mountId) return
      clearTimeout(this.loadTimeoutTimer)
      this.#setState({
        status: PLAYER_STATES.ERROR,
        errorMessage: 'Direct MP4/WebM source failed to load or format is unsupported.'
      })
    }

    videoEl.load()

    this.loadTimeoutTimer = setTimeout(() => {
      if (this.currentMountId === mountId && this.state.status === PLAYER_STATES.LOADING) {
        this.#setState({
          status: PLAYER_STATES.UNAVAILABLE,
          errorMessage: 'Video loading timed out.'
        })
      }
    }, 9000)
  }

  #playSegmentAt(mountId, segIdx) {
    if (this.currentMountId !== mountId) return
    const seg = this.activeSegments[segIdx]
    if (!seg) {
      this.pause()
      this.#setState({ status: PLAYER_STATES.ENDED })
      this.onAllSegmentsEnd?.()
      return
    }

    this.activeSegmentIndex = segIdx
    this.remainingSegmentMs = seg.duration * 1000
    this.#setState({
      currentSegmentIndex: segIdx,
      currentSegmentLabel: seg.label,
      clipStart: seg.start,
      clipDuration: seg.duration
    })

    if (this.ytPlayer) {
      try {
        this.#applyVolumeToYouTube(this.ytPlayer)
        this.ytPlayer.seekTo(seg.start, true)
        this.ytPlayer.playVideo()
        this.#setState({ status: PLAYER_STATES.PLAYING })
        this.#armSegmentEndTimer(mountId, this.remainingSegmentMs)
      } catch {
        this.#setState({ status: PLAYER_STATES.ERROR, errorMessage: 'Failed to seek YouTube segment.' })
      }
    } else if (this.videoEl) {
      this.videoEl.muted = this.state.muted
      this.videoEl.volume = this.state.muted ? 0 : this.state.volume / 100
      try {
        if (Number.isFinite(this.videoEl.duration) && seg.start < this.videoEl.duration) {
          this.videoEl.currentTime = seg.start
        }
      } catch {}
      this.videoEl.play().then(() => {
        if (this.currentMountId !== mountId) return
        this.#setState({ status: PLAYER_STATES.PLAYING })
        this.#armSegmentEndTimer(mountId, this.remainingSegmentMs)
      }).catch(() => {
        if (this.currentMountId !== mountId) return
        this.#setState({
          status: PLAYER_STATES.PAUSED,
          errorMessage: 'Autoplay blocked by browser — press Replay to start.'
        })
      })
    }
  }

  #armSegmentEndTimer(mountId, durationMs) {
    if (this.clipStopTimer) clearTimeout(this.clipStopTimer)
    this.segmentStartedAtMs = Date.now()
    this.remainingSegmentMs = Math.max(100, durationMs)
    this.clipStopTimer = setTimeout(() => {
      if (this.currentMountId !== mountId) return
      this.remainingSegmentMs = 0
      this.#advanceOrFinish(mountId)
    }, this.remainingSegmentMs)
  }

  #advanceOrFinish(mountId) {
    if (this.currentMountId !== mountId) return
    const nextIdx = this.activeSegmentIndex + 1
    if (nextIdx < this.activeSegments.length) {
      try {
        this.ytPlayer?.pauseVideo?.()
        this.videoEl?.pause?.()
      } catch {}
      this.#setState({ status: PLAYER_STATES.TRANSITIONING })
      this.transitionTimer = setTimeout(() => {
        this.#playSegmentAt(mountId, nextIdx)
      }, 400)
    } else {
      this.pause()
      this.#setState({ status: PLAYER_STATES.ENDED })
      this.onAllSegmentsEnd?.()
    }
  }

  pause() {
    if (this.clipStopTimer) {
      clearTimeout(this.clipStopTimer)
      this.clipStopTimer = null
      const elapsed = Date.now() - this.segmentStartedAtMs
      this.remainingSegmentMs = Math.max(0, this.remainingSegmentMs - Math.max(0, elapsed))
    }
    if (this.transitionTimer) {
      clearTimeout(this.transitionTimer)
      this.transitionTimer = null
    }
    try {
      this.ytPlayer?.pauseVideo?.()
      this.videoEl?.pause?.()
    } catch {}
    if (this.state.status === PLAYER_STATES.PLAYING || this.state.status === PLAYER_STATES.TRANSITIONING) {
      this.#setState({ status: PLAYER_STATES.PAUSED })
    }
  }

  /**
   * Resumes playback from the paused position for the remaining segment duration.
   */
  resume() {
    if (this.state.status !== PLAYER_STATES.PAUSED) return
    const mountId = this.currentMountId
    if (this.remainingSegmentMs <= 150) {
      this.#advanceOrFinish(mountId)
      return
    }
    try {
      if (this.ytPlayer) {
        this.#applyVolumeToYouTube(this.ytPlayer)
        this.ytPlayer.playVideo()
      } else if (this.videoEl) {
        this.videoEl.muted = this.state.muted
        this.videoEl.volume = this.state.muted ? 0 : this.state.volume / 100
        this.videoEl.play()
      }
      this.#setState({ status: PLAYER_STATES.PLAYING })
      this.#armSegmentEndTimer(mountId, this.remainingSegmentMs)
    } catch {}
  }

  replaySegment() {
    const mountId = this.currentMountId
    if (this.activeSegments.length === 0) return
    this.#playSegmentAt(mountId, 0)
  }

  setVolume(vol) {
    const v = clampVol(vol)
    this.#setState({ volume: v, muted: v === 0 })
    this.#saveAudioPrefs()
    this.#applyVolumeToYouTube(this.ytPlayer)
    try {
      if (this.videoEl) {
        this.videoEl.volume = v / 100
        this.videoEl.muted = v === 0
      }
    } catch {}
  }

  toggleMute() {
    const nextMuted = !this.state.muted
    this.#setState({ muted: nextMuted })
    this.#saveAudioPrefs()
    this.#applyVolumeToYouTube(this.ytPlayer)
    try {
      if (this.videoEl) this.videoEl.muted = nextMuted
    } catch {}
  }
}

function clampVol(v) {
  return Math.max(0, Math.min(100, Math.round(Number(v) || 0)))
}
