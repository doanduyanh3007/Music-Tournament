/**
 * Local microphone singing-activity detector using Web Audio API.
 *
 * Evaluates vocal-band RMS energy, autocorrelation F0 pitch stability in human
 * singing range (85-1100 Hz), and subtracts baseline ambient floor so brief
 * noises or speaker bleed do not trigger false violations.
 * Never records or uploads raw audio.
 */
export class AudioActivityDetectionService {
  constructor() {
    this.stream = null
    this.audioCtx = null
    this.analyser = null
    this.source = null
    this.timerId = null
    this.isRunning = false
    this.onSignal = null
    this.ambientFloor = 0.018
    this.pitchWindow = []
  }

  async requestPermission() {
    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
      return { granted: false, reason: 'Microphone API unavailable in this browser.' }
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: {
          echoCancellation: true,
          noiseSuppression: true,
          autoGainControl: true
        },
        video: false
      })
      this.stream = stream
      return { granted: true, stream }
    } catch (err) {
      return { granted: false, reason: err?.message || 'Microphone permission denied.' }
    }
  }

  async startMonitoring({ onSignal = null } = {}) {
    this.stopMonitoring({ keepStream: true })
    this.onSignal = onSignal
    this.pitchWindow = []
    this.ambientFloor = 0.018

    if (!this.stream) {
      const perm = await this.requestPermission()
      if (!perm.granted) return { started: false, reason: perm.reason }
    }

    if (typeof window === 'undefined') {
      return { started: false, reason: 'Browser AudioContext unavailable' }
    }

    const AudioCtx = window.AudioContext || window.webkitAudioContext
    this.audioCtx = new AudioCtx()
    this.source = this.audioCtx.createMediaStreamSource(this.stream)
    this.analyser = this.audioCtx.createAnalyser()
    this.analyser.fftSize = 2048
    this.analyser.smoothingTimeConstant = 0.75
    this.source.connect(this.analyser)

    const timeBuf = new Float32Array(this.analyser.fftSize)
    const freqBuf = new Uint8Array(this.analyser.frequencyBinCount)

    this.isRunning = true
    this.timerId = setInterval(() => {
      if (!this.isRunning || !this.analyser) return
      this.analyser.getFloatTimeDomainData(timeBuf)
      this.analyser.getByteFrequencyData(freqBuf)
      const signal = this.#analyzeAudioFrame(timeBuf, freqBuf, this.audioCtx.sampleRate)
      if (this.onSignal) this.onSignal(signal)
    }, 150)

    return { started: true }
  }

  #analyzeAudioFrame(timeBuf, freqBuf, sampleRate) {
    // 1. RMS energy
    let sumSq = 0
    for (let i = 0; i < timeBuf.length; i++) {
      sumSq += timeBuf[i] * timeBuf[i]
    }
    const rms = Math.sqrt(sumSq / timeBuf.length)

    // Slowly adapt ambient noise floor upward/downward when signal is quiet
    if (rms < this.ambientFloor * 1.4) {
      this.ambientFloor = this.ambientFloor * 0.9 + rms * 0.1
    }

    // 2. Vocal frequency band ratio (180Hz - 3400Hz)
    const binHz = sampleRate / (freqBuf.length * 2)
    const lowBin = Math.max(1, Math.floor(180 / binHz))
    const highBin = Math.min(freqBuf.length - 1, Math.floor(3400 / binHz))
    let vocalSum = 0
    let totalSum = 0
    for (let i = 0; i < freqBuf.length; i++) {
      totalSum += freqBuf[i]
      if (i >= lowBin && i <= highBin) vocalSum += freqBuf[i]
    }
    const vocalRatio = totalSum > 0 ? vocalSum / totalSum : 0

    // 3. Autocorrelation F0 pitch detection in singing range (85-1100 Hz)
    const pitchHz = detectPitchAutocorrelation(timeBuf, sampleRate, rms)
    if (pitchHz > 85 && pitchHz < 1100) {
      this.pitchWindow.push(pitchHz)
      if (this.pitchWindow.length > 8) this.pitchWindow.shift()
    }

    const pitchConsistency = this.#computePitchContinuity()
    const aboveFloor = Math.max(0, rms - Math.max(0.015, this.ambientFloor * 1.6))
    const energyScore = Math.min(1, aboveFloor * 14)

    // Singing requires energy above echo floor + vocal harmonic focus + sustained pitch
    const confidence = Math.min(
      0.97,
      energyScore * 0.45 + vocalRatio * 0.25 + pitchConsistency * 0.30
    )

    return {
      rule: 'NO_SINGING',
      confidence: Number(confidence.toFixed(3)),
      intensity: Number(energyScore.toFixed(3)),
      pitchHz: pitchHz || 0,
      timestamp: Date.now(),
      detail: confidence > 0.72 ? 'Sustained vocal pitch detected' : 'Quiet listening'
    }
  }

  #computePitchContinuity() {
    if (this.pitchWindow.length < 3) return 0
    const recent = this.pitchWindow.slice(-5)
    let smoothSteps = 0
    for (let i = 1; i < recent.length; i++) {
      const ratio = recent[i] / recent[i - 1]
      if (ratio > 0.7 && ratio < 1.45) smoothSteps += 1
    }
    return Math.min(1, smoothSteps / (recent.length - 1))
  }

  stopMonitoring({ keepStream = false } = {}) {
    this.isRunning = false
    if (this.timerId) {
      clearInterval(this.timerId)
      this.timerId = null
    }
    if (this.source) {
      try { this.source.disconnect() } catch {}
      this.source = null
    }
    if (this.audioCtx) {
      try { this.audioCtx.close() } catch {}
      this.audioCtx = null
    }
    this.analyser = null
    if (!keepStream && this.stream) {
      this.stream.getTracks().forEach((t) => t.stop())
      this.stream = null
    }
  }
}

function detectPitchAutocorrelation(buf, sampleRate, rms) {
  if (rms < 0.02) return 0
  const maxSamples = Math.floor(sampleRate / 80)
  const minSamples = Math.floor(sampleRate / 1100)
  let bestOffset = -1
  let bestCorr = 0

  for (let offset = minSamples; offset < Math.min(maxSamples, buf.length / 2); offset++) {
    let corr = 0
    let normA = 0
    let normB = 0
    for (let i = 0; i < buf.length - offset; i += 2) {
      corr += buf[i] * buf[i + offset]
      normA += buf[i] * buf[i]
      normB += buf[i + offset] * buf[i + offset]
    }
    const denom = Math.sqrt(normA * normB)
    const normalized = denom > 0 ? corr / denom : 0
    if (normalized > bestCorr) {
      bestCorr = normalized
      bestOffset = offset
    }
  }

  if (bestCorr > 0.55 && bestOffset > 0) {
    return Math.round(sampleRate / bestOffset)
  }
  return 0
}
