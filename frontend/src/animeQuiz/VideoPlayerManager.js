import { PLAYER_STATES, VIDEO_SOURCE_TYPES } from './types.js'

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
 * - Displays actual YouTube video via YouTube IFrame Player API (or direct MP4/WebM).
 * - Supports single-segment and sequential multi-segment timestamp playback
 *   (e.g. Intro 0:00-0:07 -> natural transition -> Chorus 1:02-1:12 -> stop).
 * - Does not fake volume fades when the YouTube IFrame API cannot perform reliable fades.
 * - Cleans up the previous player before loading a new question; prevents simultaneous players.
 * - Reports unavailable/private/deleted/embed-blocked videos honestly without static images.
 */
export class VideoPlayerManager {
  constructor() {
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
    this.onAllSegmentsEnd = null
    this.state = {
      status: PLAYER_STATES.IDLE,
      sourceType: '',
      url: '',
      errorMessage: '',
      clipStart: 0,
      clipDuration: 20,
      segments: [],
      currentSegmentIndex: 0,
      currentSegmentLabel: '',
      volume: 80,
      muted: false
    }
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
      clipDuration: Math.max(2, Number(nextItem.clipDuration) || 20),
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
      } catch {
        // Ignore teardown failures
      }
      this.ytPlayer = null
    }
    if (this.videoEl) {
      try {
        this.videoEl.onloadedmetadata = null
        this.videoEl.onerror = null
        this.videoEl.pause()
        this.videoEl.removeAttribute('src')
        this.videoEl.load()
      } catch {
        // Ignore
      }
      this.videoEl = null
    }
    this.activeSegments = []
    this.activeSegmentIndex = 0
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
    clipDuration = 20,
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
          duration: Math.max(2, Number(clipDuration) || 20),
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
          playsinline: 1,
          start: Math.floor(firstSegment.start),
          origin: typeof window !== 'undefined' ? window.location.origin : ''
        },
        events: {
          onReady: (ev) => {
            if (this.currentMountId !== mountId) return
            clearTimeout(this.loadTimeoutTimer)
            ev.target.setVolume(this.state.muted ? 0 : this.state.volume)
            this.#playSegmentAt(mountId, 0)
            onReady?.()
          },
          onStateChange: (ev) => {
            if (this.currentMountId !== mountId) return
            if (ev.data === YT.PlayerState.PLAYING) {
              clearTimeout(this.loadTimeoutTimer)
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
      this.#playSegmentAt(mountId, 0, firstSegment)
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
    this.#setState({
      currentSegmentIndex: segIdx,
      currentSegmentLabel: seg.label,
      clipStart: seg.start,
      clipDuration: seg.duration
    })

    if (this.ytPlayer) {
      try {
        this.ytPlayer.seekTo(seg.start, true)
        this.ytPlayer.playVideo()
        this.#setState({ status: PLAYER_STATES.PLAYING })
        this.#armSegmentEndTimer(mountId, seg.duration)
      } catch {
        this.#setState({ status: PLAYER_STATES.ERROR, errorMessage: 'Failed to seek YouTube segment.' })
      }
    } else if (this.videoEl) {
      try {
        if (Number.isFinite(this.videoEl.duration) && seg.start < this.videoEl.duration) {
          this.videoEl.currentTime = seg.start
        }
      } catch {}
      this.videoEl.play().then(() => {
        if (this.currentMountId !== mountId) return
        this.#setState({ status: PLAYER_STATES.PLAYING })
        this.#armSegmentEndTimer(mountId, seg.duration)
      }).catch(() => {
        if (this.currentMountId !== mountId) return
        this.#setState({
          status: PLAYER_STATES.PAUSED,
          errorMessage: 'Autoplay blocked by browser — press Replay to start.'
        })
      })
    }
  }

  #armSegmentEndTimer(mountId, durationSec) {
    if (this.clipStopTimer) clearTimeout(this.clipStopTimer)
    this.clipStopTimer = setTimeout(() => {
      if (this.currentMountId !== mountId) return
      this.#advanceOrFinish(mountId)
    }, durationSec * 1000)
  }

  #advanceOrFinish(mountId) {
    if (this.currentMountId !== mountId) return
    const nextIdx = this.activeSegmentIndex + 1
    if (nextIdx < this.activeSegments.length) {
      // Short natural pause transition between multi-segment timestamps (no fake volume fade)
      try {
        this.ytPlayer?.pauseVideo?.()
        this.videoEl?.pause?.()
      } catch {}
      this.#setState({ status: PLAYER_STATES.TRANSITIONING })
      this.transitionTimer = setTimeout(() => {
        this.#playSegmentAt(mountId, nextIdx)
      }, 450)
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

  replaySegment() {
    const mountId = this.currentMountId
    if (this.activeSegments.length === 0) return
    this.#playSegmentAt(mountId, 0)
  }

  setVolume(vol) {
    const v = Math.max(0, Math.min(100, Number(vol) || 0))
    this.#setState({ volume: v, muted: v === 0 })
    try {
      this.ytPlayer?.setVolume?.(v)
      if (this.videoEl) {
        this.videoEl.volume = v / 100
        this.videoEl.muted = v === 0
      }
    } catch {}
  }

  toggleMute() {
    const nextMuted = !this.state.muted
    this.#setState({ muted: nextMuted })
    try {
      if (nextMuted) this.ytPlayer?.mute?.()
      else {
        this.ytPlayer?.unMute?.()
        this.ytPlayer?.setVolume?.(this.state.volume)
      }
      if (this.videoEl) this.videoEl.muted = nextMuted
    } catch {}
  }
}
