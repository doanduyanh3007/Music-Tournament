/**
 * Local webcam pose, movement, and experimental facial expression detector.
 *
 * Uses MediaPipe PoseLandmarker (when browser WASM/CDN is reachable) and
 * seamlessly falls back to a local regional motion-energy & silhouette estimator
 * on an offscreen canvas when offline. Never stores or uploads raw video frames.
 */
export class PoseDetectionService {
  constructor() {
    this.stream = null
    this.videoEl = null
    this.canvasEl = null
    this.ctx = null
    this.rafId = null
    this.isRunning = false
    this.engineType = 'idle' // 'mediapipe' | 'local-motion' | 'idle'
    this.poseLandmarker = null
    this.prevFrameData = null
    this.landmarkHistory = [] // recent { yMid, xMid, wristSpread, headMotion, timestamp }
    this.onSignal = null
    this.activeMode = 'NO_DANCING' // 'NO_DANCING' | 'STILL_MODE' | 'POKER_FACE'
    this.lastAnalysisAt = 0
  }

  async requestPermission() {
    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
      return { granted: false, reason: 'Camera API unavailable in this browser.' }
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { width: 320, height: 240, facingMode: 'user' },
        audio: false
      })
      this.stream = stream
      return { granted: true, stream }
    } catch (err) {
      return { granted: false, reason: err?.message || 'Camera permission denied.' }
    }
  }

  async startMonitoring({ mode = 'NO_DANCING', previewVideoEl = null, onSignal = null } = {}) {
    this.stopMonitoring({ keepStream: true })
    this.activeMode = mode
    this.onSignal = onSignal
    this.landmarkHistory = []
    this.prevFrameData = null

    if (!this.stream) {
      const perm = await this.requestPermission()
      if (!perm.granted) {
        return { started: false, reason: perm.reason }
      }
    }

    if (typeof document === 'undefined') {
      return { started: false, reason: 'DOM unavailable' }
    }

    this.videoEl = previewVideoEl || document.createElement('video')
    this.videoEl.srcObject = this.stream
    this.videoEl.muted = true
    this.videoEl.playsInline = true
    await this.videoEl.play().catch(() => {})

    this.canvasEl = document.createElement('canvas')
    this.canvasEl.width = 96
    this.canvasEl.height = 72
    this.ctx = this.canvasEl.getContext('2d', { willReadFrequently: true })

    // Try loading MediaPipe PoseLandmarker asynchronously without blocking startup
    this.engineType = 'local-motion'
    this.#tryInitMediaPipe()

    this.isRunning = true
    this.#loop()
    return { started: true, engineType: this.engineType }
  }

  async #tryInitMediaPipe() {
    if (this.poseLandmarker) {
      this.engineType = 'mediapipe'
      return
    }
    try {
      const vision = await import(/* @vite-ignore */ 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/vision_bundle.mjs')
      const fileset = await vision.FilesetResolver.forVisionTasks(
        'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm'
      )
      this.poseLandmarker = await vision.PoseLandmarker.createFromOptions(fileset, {
        baseOptions: {
          modelAssetPath: 'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task'
        },
        runningMode: 'VIDEO',
        numPoses: 1
      })
      if (this.isRunning) {
        this.engineType = 'mediapipe'
      }
    } catch {
      // Offline or blocked CDN: remain on local-motion estimator transparently
      this.engineType = 'local-motion'
    }
  }

  #loop() {
    if (!this.isRunning) return
    const now = performance.now()
    if (now - this.lastAnalysisAt >= 120) {
      this.lastAnalysisAt = now
      this.#analyzeFrame(Date.now(), now)
    }
    this.rafId = requestAnimationFrame(() => this.#loop())
  }

  #analyzeFrame(timestampMs, perfNowMs) {
    if (!this.videoEl || this.videoEl.readyState < 2) return

    let sample = null
    if (this.engineType === 'mediapipe' && this.poseLandmarker) {
      try {
        const res = this.poseLandmarker.detectForVideo(this.videoEl, perfNowMs)
        const lm = res?.landmarks?.[0]
        if (lm && lm.length >= 25) {
          const nose = lm[0]
          const lShoulder = lm[11]
          const rShoulder = lm[12]
          const lWrist = lm[15]
          const rWrist = lm[16]
          sample = {
            xMid: (lShoulder.x + rShoulder.x) / 2,
            yMid: (lShoulder.y + rShoulder.y) / 2,
            headY: nose.y,
            headX: nose.x,
            armEnergy: Math.abs(lWrist.y - lShoulder.y) + Math.abs(rWrist.y - rShoulder.y),
            visibility: Math.min(lShoulder.visibility ?? 0.8, rShoulder.visibility ?? 0.8)
          }
        }
      } catch {
        this.engineType = 'local-motion'
      }
    }

    if (!sample) {
      sample = this.#estimateLocalMotionSample()
    }

    if (!sample) return
    this.landmarkHistory.push({ ...sample, timestamp: timestampMs })
    if (this.landmarkHistory.length > 20) this.landmarkHistory.shift()

    const evaluated = this.#evaluateMotionWindow()
    if (evaluated && this.onSignal) {
      this.onSignal({
        rule: this.activeMode,
        confidence: evaluated.confidence,
        intensity: evaluated.intensity,
        timestamp: timestampMs,
        engineType: this.engineType,
        detail: evaluated.detail
      })
    }
  }

  #estimateLocalMotionSample() {
    if (!this.ctx || !this.videoEl) return null
    const w = this.canvasEl.width
    const h = this.canvasEl.height
    this.ctx.drawImage(this.videoEl, 0, 0, w, h)
    const frame = this.ctx.getImageData(0, 0, w, h).data

    if (!this.prevFrameData) {
      this.prevFrameData = new Uint8ClampedArray(frame)
      return { xMid: 0.5, yMid: 0.5, headY: 0.25, headX: 0.5, armEnergy: 0, motionDelta: 0, headDelta: 0, visibility: 0.8 }
    }

    let totalMotion = 0
    let headMotion = 0
    let armMotion = 0
    let weightedX = 0
    let weightedY = 0
    let motionPixels = 0

    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const idx = (y * w + x) * 4
        const diff =
          (Math.abs(frame[idx] - this.prevFrameData[idx]) +
            Math.abs(frame[idx + 1] - this.prevFrameData[idx + 1]) +
            Math.abs(frame[idx + 2] - this.prevFrameData[idx + 2])) /
          3
        if (diff > 18) {
          totalMotion += diff
          motionPixels += 1
          weightedX += x / w
          weightedY += y / h
          if (y < h * 0.42 && x > w * 0.25 && x < w * 0.75) {
            headMotion += diff
          } else {
            armMotion += diff
          }
        }
      }
    }

    this.prevFrameData.set(frame)
    const pixelCount = w * h
    const normMotion = Math.min(1, totalMotion / (pixelCount * 16))
    const normHead = Math.min(1, headMotion / (pixelCount * 4))
    const normArm = Math.min(1, armMotion / (pixelCount * 10))

    return {
      xMid: motionPixels > 10 ? weightedX / motionPixels : 0.5,
      yMid: motionPixels > 10 ? weightedY / motionPixels : 0.5,
      headY: 0.25 + normHead * 0.1,
      headX: 0.5,
      armEnergy: normArm,
      motionDelta: normMotion,
      headDelta: normHead,
      visibility: 0.82
    }
  }

  #evaluateMotionWindow() {
    if (this.landmarkHistory.length < 4) {
      return { confidence: 0.1, intensity: 0, detail: 'Calibrating pose baseline' }
    }

    const recent = this.landmarkHistory.slice(-10)
    let displacementSum = 0
    let signChanges = 0
    let prevDy = 0

    for (let i = 1; i < recent.length; i++) {
      const a = recent[i - 1]
      const b = recent[i]
      const dx = b.xMid - a.xMid
      const dy = b.yMid - a.yMid
      const step = Math.hypot(dx, dy) + Math.abs((b.armEnergy || 0) - (a.armEnergy || 0)) * 0.5 + (b.motionDelta || 0) * 0.7
      displacementSum += step
      if (i > 1 && Math.sign(dy) !== 0 && Math.sign(dy) === -Math.sign(prevDy) && Math.abs(dy) > 0.008) {
        signChanges += 1
      }
      if (Math.abs(dy) > 0.005) prevDy = dy
    }

    const avgDisplacement = displacementSum / (recent.length - 1)

    if (this.activeMode === 'NO_DANCING') {
      // Rhythmic dancing combines elevated movement + periodic directional oscillation
      const rhythmBoost = Math.min(0.35, signChanges * 0.1)
      const intensity = Math.min(1, avgDisplacement * 5.2 + rhythmBoost)
      const confidence = Math.min(0.96, intensity * 0.92)
      return {
        confidence,
        intensity,
        detail: intensity > 0.7 ? 'Sustained rhythmic movement detected' : 'Calm posture'
      }
    }

    if (this.activeMode === 'STILL_MODE') {
      // Ignore small micro-movements (< 0.045), flag sustained large displacement
      const adjusted = Math.max(0, avgDisplacement - 0.045)
      const intensity = Math.min(1, adjusted * 7.5)
      const confidence = Math.min(0.95, intensity * 0.9)
      return {
        confidence,
        intensity,
        detail: intensity > 0.68 ? 'Excessive body movement detected' : 'Holding still'
      }
    }

    // Experimental POKER_FACE: looks at rapid upper-head / facial zone jitter
    const avgHead = recent.reduce((acc, s) => acc + (s.headDelta || 0), 0) / recent.length
    const intensity = Math.min(1, avgHead * 3.8)
    const confidence = Math.min(0.88, intensity * 0.86)
    return {
      confidence,
      intensity,
      detail: intensity > 0.75 ? 'Noticeable facial/head reaction [Experimental]' : 'Neutral expression'
    }
  }

  stopMonitoring({ keepStream = false } = {}) {
    this.isRunning = false
    if (this.rafId) {
      cancelAnimationFrame(this.rafId)
      this.rafId = null
    }
    if (this.videoEl) {
      this.videoEl.srcObject = null
      this.videoEl = null
    }
    if (!keepStream && this.stream) {
      this.stream.getTracks().forEach((t) => t.stop())
      this.stream = null
    }
    this.engineType = 'idle'
  }
}
