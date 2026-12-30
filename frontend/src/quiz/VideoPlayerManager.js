import { extractYouTubeId } from './songDatabase.js'

let ytApiPromise = null

function loadYouTubeIframeApi() {
  if (typeof window === 'undefined') return Promise.reject(new Error('No window'))
  if (window.YT && window.YT.Player) return Promise.resolve(window.YT)
  if (ytApiPromise) return ytApiPromise

  ytApiPromise = new Promise((resolve, reject) => {
    const timeout = setTimeout(() => reject(new Error('YouTube IFrame API load timeout')), 8000)
    const prevReady = window.onYouTubeIframeAPIReady
    window.onYouTubeIframeAPIReady = () => {
      clearTimeout(timeout)
      if (typeof prevReady === 'function') prevReady()
      resolve(window.YT)
    }

    const existingScript = document.querySelector('script[src*="youtube.com/iframe_api"]')
    if (!existingScript) {
      const tag = document.createElement('script')
      tag.src = 'https://www.youtube.com/iframe_api'
      tag.async = true
      tag.onerror = () => {
        clearTimeout(timeout)
        reject(new Error('Failed to load YouTube IFrame API'))
      }
      document.head.appendChild(tag)
    }
  })

  return ytApiPromise
}

/**
 * Manages video playback for one question at a time:
 * - Authorized YouTube embeds (via YouTube IFrame Player API)
 * - Direct MP4/WebM <video> sources
 * - Automatic clipStart seeking & clipDuration stop timers
 * - Strict resource cleanup between questions
 * - Loading, error, and fallback states (never substitutes a static image)
 */
export class VideoPlayerManager {
  constructor() {
    this.ytPlayer = null
    this.videoEl = null
    this.clipStopTimer = null
    this.loadTimeoutTimer = null
    this.state = {
      status: 'idle', // 'idle' | 'loading' | 'playing' | 'paused' | 'ended' | 'error'
      sourceType: 'youtube',
      errorMessage: '',
      clipStart: 0,
      clipDuration: 20,
      volume: 80,
      muted: false,
      blindMode: false
    }
    this.listeners = new Set()
    this.currentMountId = 0
  }

  subscribe(fn) {
    this.listeners.add(fn)
    fn({ ...this.state })
    return () => this.listeners.delete(fn)
  }

  #emit() {
    const snapshot = { ...this.state }
    this.listeners.forEach((fn) => fn(snapshot))
  }

  #setState(patch) {
    this.state = { ...this.state, ...patch }
    this.#emit()
  }

  /**
   * Releases previous video players and timers cleanly before loading the next question.
   */
  cleanup() {
    this.currentMountId += 1
    if (this.clipStopTimer) {
      clearTimeout(this.clipStopTimer)
      this.clipStopTimer = null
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
        // Ignore teardown errors
      }
      this.ytPlayer = null
    }
    if (this.videoEl) {
      try {
        this.videoEl.pause()
        this.videoEl.removeAttribute('src')
        this.videoEl.load()
      } catch {
        // Ignore
      }
      this.videoEl = null
    }
    this.#setState({ status: 'idle', errorMessage: '' })
  }

  async loadAndPlay({
    containerEl,
    videoEl = null,
    url,
    sourceType = 'youtube',
    clipStart = 0,
    clipDuration = 20,
    blindMode = false,
    onSegmentEnd = null,
    onReady = null
  }) {
    this.cleanup()
    const mountId = this.currentMountId

    if (!url) {
      this.#setState({
        status: 'error',
        errorMessage: 'No video URL configured for this question.',
        sourceType,
        clipStart,
        clipDuration,
        blindMode
      })
      return
    }

    this.#setState({
      status: 'loading',
      sourceType,
      errorMessage: '',
      clipStart: Math.max(0, clipStart),
      clipDuration: Math.max(2, clipDuration),
      blindMode
    })

    if (sourceType === 'youtube') {
      const videoId = extractYouTubeId(url)
      if (!videoId) {
        this.#setState({
          status: 'error',
          errorMessage: 'Invalid YouTube video URL.'
        })
        return
      }
      await this.#mountYouTube({
        mountId,
        containerEl,
        videoId,
        clipStart,
        clipDuration,
        onSegmentEnd,
        onReady
      })
    } else {
      this.#mountHtml5Video({
        mountId,
        videoEl,
        url,
        clipStart,
        clipDuration,
        onSegmentEnd,
        onReady
      })
    }
  }

  async #mountYouTube({ mountId, containerEl, videoId, clipStart, clipDuration, onSegmentEnd, onReady }) {
    if (!containerEl) return

    this.loadTimeoutTimer = setTimeout(() => {
      if (this.currentMountId === mountId && this.state.status === 'loading') {
        this.#setState({
          status: 'error',
          errorMessage: 'YouTube video took too long to buffer or embedding is blocked.'
        })
      }
    }, 9500)

    try {
      const YT = await loadYouTubeIframeApi()
      if (this.currentMountId !== mountId) return

      containerEl.innerHTML = ''
      const targetDiv = document.createElement('div')
      containerEl.appendChild(targetDiv)

      this.ytPlayer = new YT.Player(targetDiv, {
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
          start: Math.floor(clipStart),
          end: Math.floor(clipStart + clipDuration),
          origin: window.location.origin
        },
        events: {
          onReady: (ev) => {
            if (this.currentMountId !== mountId) return
            clearTimeout(this.loadTimeoutTimer)
            ev.target.setVolume(this.state.muted ? 0 : this.state.volume)
            ev.target.seekTo(clipStart, true)
            ev.target.playVideo()
            this.#setState({ status: 'playing' })
            this.#armStopTimer(mountId, clipDuration, onSegmentEnd)
            onReady?.()
          },
          onStateChange: (ev) => {
            if (this.currentMountId !== mountId) return
            if (ev.data === YT.PlayerState.PLAYING) {
              clearTimeout(this.loadTimeoutTimer)
              this.#setState({ status: 'playing' })
            } else if (ev.data === YT.PlayerState.ENDED) {
              this.#setState({ status: 'ended' })
              onSegmentEnd?.()
            }
          },
          onError: (ev) => {
            if (this.currentMountId !== mountId) return
            clearTimeout(this.loadTimeoutTimer)
            const code = ev?.data
            const reason = code === 101 || code === 150
              ? 'This YouTube video restricts embedded playback (Error ' + code + ').'
              : 'YouTube playback failed (Error ' + code + ').'
            this.#setState({ status: 'error', errorMessage: reason })
          }
        }
      })
    } catch (err) {
      if (this.currentMountId !== mountId) return
      clearTimeout(this.loadTimeoutTimer)
      this.#setState({
        status: 'error',
        errorMessage: err?.message || 'Unable to load YouTube player.'
      })
    }
  }

  #mountHtml5Video({ mountId, videoEl, url, clipStart, clipDuration, onSegmentEnd, onReady }) {
    if (!videoEl) {
      this.#setState({ status: 'error', errorMessage: 'Video element not mounted.' })
      return
    }
    this.videoEl = videoEl
    videoEl.src = url
    videoEl.volume = this.state.muted ? 0 : this.state.volume / 100
    videoEl.muted = this.state.muted

    const handleLoaded = () => {
      if (this.currentMountId !== mountId) return
      clearTimeout(this.loadTimeoutTimer)
      try {
        videoEl.currentTime = clipStart
      } catch {
        // Ignore seek constraint before metadata
      }
      videoEl.play().then(() => {
        if (this.currentMountId !== mountId) return
        this.#setState({ status: 'playing' })
        this.#armStopTimer(mountId, clipDuration, onSegmentEnd)
        onReady?.()
      }).catch(() => {
        if (this.currentMountId !== mountId) return
        this.#setState({
          status: 'paused',
          errorMessage: 'Browser blocked autoplay — click Play Clip to start.'
        })
      })
    }

    const handleError = () => {
      if (this.currentMountId !== mountId) return
      clearTimeout(this.loadTimeoutTimer)
      this.#setState({
        status: 'error',
        errorMessage: 'MP4 video source failed to load or codec is unsupported.'
      })
    }

    videoEl.onloadedmetadata = handleLoaded
    videoEl.onerror = handleError
    videoEl.load()

    this.loadTimeoutTimer = setTimeout(() => {
      if (this.currentMountId === mountId && this.state.status === 'loading') {
        this.#setState({ status: 'error', errorMessage: 'Video loading timed out.' })
      }
    }, 9000)
  }

  #armStopTimer(mountId, durationSeconds, onSegmentEnd) {
    if (this.clipStopTimer) clearTimeout(this.clipStopTimer)
    this.clipStopTimer = setTimeout(() => {
      if (this.currentMountId !== mountId) return
      this.pause()
      this.#setState({ status: 'ended' })
      onSegmentEnd?.()
    }, durationSeconds * 1000)
  }

  pause() {
    if (this.clipStopTimer) {
      clearTimeout(this.clipStopTimer)
      this.clipStopTimer = null
    }
    try {
      this.ytPlayer?.pauseVideo?.()
      this.videoEl?.pause?.()
    } catch {}
    if (this.state.status === 'playing') {
      this.#setState({ status: 'paused' })
    }
  }

  resume(remainingDuration = null, onSegmentEnd = null) {
    const mountId = this.currentMountId
    try {
      this.ytPlayer?.playVideo?.()
      this.videoEl?.play?.()
      this.#setState({ status: 'playing' })
      if (remainingDuration && remainingDuration > 0) {
        this.#armStopTimer(mountId, remainingDuration, onSegmentEnd)
      }
    } catch {}
  }

  replaySegment(onSegmentEnd = null) {
    const mountId = this.currentMountId
    const { clipStart, clipDuration } = this.state
    try {
      if (this.ytPlayer) {
        this.ytPlayer.seekTo(clipStart, true)
        this.ytPlayer.playVideo()
      } else if (this.videoEl) {
        this.videoEl.currentTime = clipStart
        this.videoEl.play()
      }
      this.#setState({ status: 'playing' })
      this.#armStopTimer(mountId, clipDuration, onSegmentEnd)
    } catch {}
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
