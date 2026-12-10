import { ref, readonly } from 'vue'
import {
  AUDIO_ZONES,
  BGM_PROFILES,
  AMBIENT_LAYERS,
  SFX_CATALOG,
  resolveCaseAudioProfile
} from './audioManifest.js'

const STORAGE_PREFIX = 'ckat_audio_prefs_'

const DEFAULT_SETTINGS = {
  masterVolume: 0.78,
  bgmVolume: 0.45,
  ambientVolume: 0.50,
  sfxVolume: 0.65,
  muted: false
}

function clamp01(val, fallback) {
  const num = Number(val)
  if (Number.isNaN(num)) return fallback
  return Math.max(0, Math.min(1, Math.round(num * 100) / 100))
}

function safeStorageGet(key) {
  try {
    return typeof localStorage !== 'undefined' ? localStorage.getItem(key) : null
  } catch {
    return null
  }
}

function safeStorageSet(key, val) {
  try {
    if (typeof localStorage !== 'undefined') localStorage.setItem(key, val)
  } catch {}
}

class DetectiveAudioManager {
  constructor() {
    this.ctx = null
    this.masterGain = null
    this.bgmBus = null
    this.ambientBus = null
    this.sfxBus = null
    this.noiseBuffer = null

    this.activePlayerKey = 'default'
    this.settings = ref({ ...DEFAULT_SETTINGS })
    this.unlocked = ref(false)
    this.currentZone = ref(AUDIO_ZONES.IDLE)
    this.activeAmbientProfile = ref(null)
    this.activeAmbientLayers = ref([])
    this.lastError = ref('')

    this._bgmTimer = null
    this._bgmStep = 0
    this._bgmFadeGain = null
    this._activeBgmBufferSrc = null
    this._ambientHandles = new Map() // layerKey -> { stop, gainNode }
    this._bufferCache = new Map() // url -> AudioBuffer | null
    this._lastSfxTime = new Map()
    this._gestureBound = false

    this.loadSettingsForPlayer('default')
  }

  loadSettingsForPlayer(playerKey = 'default') {
    this.activePlayerKey = playerKey || 'default'
    const raw = safeStorageGet(`${STORAGE_PREFIX}${this.activePlayerKey}`)
    if (!raw) {
      this.settings.value = { ...DEFAULT_SETTINGS }
    } else {
      try {
        const parsed = JSON.parse(raw)
        this.settings.value = {
          masterVolume: clamp01(parsed.masterVolume, DEFAULT_SETTINGS.masterVolume),
          bgmVolume: clamp01(parsed.bgmVolume, DEFAULT_SETTINGS.bgmVolume),
          ambientVolume: clamp01(parsed.ambientVolume, DEFAULT_SETTINGS.ambientVolume),
          sfxVolume: clamp01(parsed.sfxVolume, DEFAULT_SETTINGS.sfxVolume),
          muted: Boolean(parsed.muted)
        }
      } catch {
        this.settings.value = { ...DEFAULT_SETTINGS }
      }
    }
    this._applyGains(true)
  }

  saveSettings() {
    safeStorageSet(`${STORAGE_PREFIX}${this.activePlayerKey}`, JSON.stringify(this.settings.value))
  }

  updateSetting(patch) {
    const cur = this.settings.value
    const next = {
      masterVolume: 'masterVolume' in patch ? clamp01(patch.masterVolume, cur.masterVolume) : cur.masterVolume,
      bgmVolume: 'bgmVolume' in patch ? clamp01(patch.bgmVolume, cur.bgmVolume) : cur.bgmVolume,
      ambientVolume: 'ambientVolume' in patch ? clamp01(patch.ambientVolume, cur.ambientVolume) : cur.ambientVolume,
      sfxVolume: 'sfxVolume' in patch ? clamp01(patch.sfxVolume, cur.sfxVolume) : cur.sfxVolume,
      muted: 'muted' in patch ? Boolean(patch.muted) : cur.muted
    }
    this.settings.value = next
    this.saveSettings()
    this._applyGains(false)
    // Unlock immediately if user adjusted audio slider or unmuted
    if (!next.muted && next.masterVolume > 0) {
      this.unlock()
    }
  }

  toggleMute() {
    this.updateSetting({ muted: !this.settings.value.muted })
  }

  bindUserGestureUnlock() {
    if (this._gestureBound || typeof window === 'undefined') return
    this._gestureBound = true
    const handler = () => {
      this.unlock()
    }
    window.addEventListener('pointerdown', handler, { passive: true })
    window.addEventListener('keydown', handler, { passive: true })
  }

  _ensureContext() {
    if (this.ctx) return this.ctx
    if (typeof window === 'undefined') return null
    const AudioCtx = window.AudioContext || window.webkitAudioContext
    if (!AudioCtx) return null
    try {
      const ctx = new AudioCtx()
      const master = ctx.createGain()
      const bgm = ctx.createGain()
      const ambient = ctx.createGain()
      const sfx = ctx.createGain()

      bgm.connect(master)
      ambient.connect(master)
      sfx.connect(master)
      master.connect(ctx.destination)

      this.ctx = ctx
      this.masterGain = master
      this.bgmBus = bgm
      this.ambientBus = ambient
      this.sfxBus = sfx
      this._createNoiseBuffer()
      this._applyGains(true)
      return ctx
    } catch (e) {
      this.lastError.value = e?.message || 'AudioContext unavailable'
      return null
    }
  }

  _createNoiseBuffer() {
    if (!this.ctx || this.noiseBuffer) return
    const length = this.ctx.sampleRate * 3
    const buffer = this.ctx.createBuffer(1, length, this.ctx.sampleRate)
    const data = buffer.getChannelData(0)
    // Pink-ish warm noise (b0..b2 Paul Kellet approximation) to avoid harsh static
    let b0 = 0
    let b1 = 0
    let b2 = 0
    for (let i = 0; i < length; i++) {
      const white = Math.random() * 2 - 1
      b0 = 0.99765 * b0 + white * 0.099046
      b1 = 0.96300 * b1 + white * 0.2965164
      b2 = 0.57000 * b2 + white * 1.0526913
      data[i] = (b0 + b1 + b2 + white * 0.1848) * 0.16
    }
    this.noiseBuffer = buffer
  }

  unlock() {
    const ctx = this._ensureContext()
    if (!ctx) return false
    try {
      if (ctx.state === 'suspended') {
        ctx.resume().catch(() => {})
      }
      this.unlocked.value = true
      this._applyGains(false)
      // If a zone/ambient was requested before first user gesture, start smoothly now
      if (this.currentZone.value !== AUDIO_ZONES.IDLE && !this._bgmTimer && !this._activeBgmBufferSrc) {
        this._startBgmForZone(this.currentZone.value)
      }
      if (this.activeAmbientLayers.value.length && this._ambientHandles.size === 0) {
        this._syncAmbientHandles(this.activeAmbientLayers.value)
      }
      return true
    } catch {
      return false
    }
  }

  _effectiveDuckFactor() {
    // Gently duck BGM/ambient while reading official evidence papers so concentration stays effortless
    return this.currentZone.value === AUDIO_ZONES.READING ? 0.58 : 1.0
  }

  _applyGains(immediate = false) {
    if (!this.ctx || !this.masterGain) return
    const s = this.settings.value
    const now = this.ctx.currentTime
    const masterTarget = s.muted ? 0 : s.masterVolume
    const duck = this._effectiveDuckFactor()
    const bgmTarget = s.bgmVolume * duck
    const ambTarget = s.ambientVolume * (this.currentZone.value === AUDIO_ZONES.READING ? 0.72 : 1.0)
    const sfxTarget = s.sfxVolume

    if (immediate) {
      this.masterGain.gain.setValueAtTime(masterTarget, now)
      this.bgmBus.gain.setValueAtTime(bgmTarget, now)
      this.ambientBus.gain.setValueAtTime(ambTarget, now)
      this.sfxBus.gain.setValueAtTime(sfxTarget, now)
    } else {
      this.masterGain.gain.setTargetAtTime(masterTarget, now, 0.04)
      this.bgmBus.gain.setTargetAtTime(bgmTarget, now, 0.18)
      this.ambientBus.gain.setTargetAtTime(ambTarget, now, 0.22)
      this.sfxBus.gain.setTargetAtTime(sfxTarget, now, 0.04)
    }
  }

  async _tryLoadExternalBuffer(url) {
    if (!url || !this.ctx) return null
    if (this._bufferCache.has(url)) return this._bufferCache.get(url)
    try {
      const resp = await fetch(url)
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`)
      const arr = await resp.arrayBuffer()
      const decoded = await this.ctx.decodeAudioData(arr)
      this._bufferCache.set(url, decoded)
      return decoded
    } catch {
      this._bufferCache.set(url, null)
      return null
    }
  }

  setZone(zone, caseSummary = null) {
    const validZone = BGM_PROFILES[zone] ? zone : AUDIO_ZONES.IDLE
    const prevZone = this.currentZone.value
    this.currentZone.value = validZone

    if (validZone === AUDIO_ZONES.IDLE) {
      this.stopAllBackground()
      return
    }

    if (prevZone !== validZone) {
      this._startBgmForZone(validZone)
    } else {
      this._applyGains(false)
    }

    if (caseSummary) {
      this.setCaseAmbient(caseSummary, validZone)
    } else if (validZone === AUDIO_ZONES.HOME) {
      this.setAmbientLayers(['office'])
    } else if (validZone === AUDIO_ZONES.LOBBY) {
      this.setAmbientLayers(['office', 'clock'])
    }
  }

  setCaseAmbient(caseSummary, zone = this.currentZone.value) {
    if (zone === AUDIO_ZONES.ENDING) {
      // Calm resolution atmosphere at ending
      this.setAmbientLayers(['office'])
      return
    }
    const profile = resolveCaseAudioProfile(caseSummary)
    this.activeAmbientProfile.value = profile
    this.setAmbientLayers(profile.layers)
  }

  setAmbientLayers(layers = []) {
    const valid = layers.filter(l => Boolean(AMBIENT_LAYERS[l]))
    const curKey = this.activeAmbientLayers.value.join(',')
    const nextKey = valid.join(',')
    if (curKey === nextKey && this._ambientHandles.size > 0) return
    this.activeAmbientLayers.value = valid
    if (!this.ctx || !this.unlocked.value) return
    this._syncAmbientHandles(valid)
  }

  stopAllBackground() {
    this._stopBgm()
    this._stopAllAmbient()
    this.activeAmbientLayers.value = []
    this.activeAmbientProfile.value = null
  }

  _stopBgm() {
    if (this._bgmTimer) {
      clearInterval(this._bgmTimer)
      this._bgmTimer = null
    }
    if (this._activeBgmBufferSrc) {
      try {
        this._activeBgmBufferSrc.stop()
      } catch {}
      this._activeBgmBufferSrc = null
    }
    if (this._bgmFadeGain && this.ctx) {
      try {
        const now = this.ctx.currentTime
        this._bgmFadeGain.gain.setTargetAtTime(0, now, 0.16)
      } catch {}
      this._bgmFadeGain = null
    }
  }

  async _startBgmForZone(zone) {
    this._stopBgm()
    const profile = BGM_PROFILES[zone]
    if (!profile || !this.ctx || !this.unlocked.value) return
    this._applyGains(false)

    const zoneGain = this.ctx.createGain()
    zoneGain.gain.setValueAtTime(0.001, this.ctx.currentTime)
    zoneGain.gain.setTargetAtTime(profile.gainTrim, this.ctx.currentTime, 0.45)
    zoneGain.connect(this.bgmBus)
    this._bgmFadeGain = zoneGain

    // Lazy load external BGM URL if provided, fallback automatically to generative noir music
    if (profile.optionalUrl) {
      const extBuf = await this._tryLoadExternalBuffer(profile.optionalUrl)
      if (extBuf && this.currentZone.value === zone && this._bgmFadeGain === zoneGain) {
        try {
          const src = this.ctx.createBufferSource()
          src.buffer = extBuf
          src.loop = true
          src.connect(zoneGain)
          src.start()
          this._activeBgmBufferSrc = src
          return
        } catch {}
      }
    }

    // Generative minimalist noir motif: never blocks on network, zero abruptness
    this._bgmStep = 0
    const playStep = () => {
      if (!this.ctx || this.currentZone.value !== zone || this.settings.value.muted) return
      const now = this.ctx.currentTime
      const intervalSemis = profile.scaleIntervals[this._bgmStep % profile.scaleIntervals.length]
      const octaveShift = this._bgmStep % 8 === 0 ? -12 : 0
      const freq = profile.rootHz * Math.pow(2, (intervalSemis + octaveShift) / 12)
      const dur = (profile.tempoMs / 1000) * 1.35

      try {
        const osc = this.ctx.createOscillator()
        const filter = this.ctx.createBiquadFilter()
        const noteGain = this.ctx.createGain()

        osc.type = profile.waveform
        osc.frequency.setValueAtTime(freq, now)

        filter.type = 'lowpass'
        filter.frequency.setValueAtTime(profile.brightnessHz, now)

        noteGain.gain.setValueAtTime(0.0001, now)
        noteGain.gain.linearRampToValueAtTime(0.28, now + 0.08)
        noteGain.gain.exponentialRampToValueAtTime(0.0008, now + dur)

        osc.connect(filter)
        filter.connect(noteGain)
        noteGain.connect(zoneGain)

        osc.start(now)
        osc.stop(now + dur + 0.05)

        // Subtle warm fifth drone every 4 beats
        if (this._bgmStep % 4 === 0) {
          const padOsc = this.ctx.createOscillator()
          const padGain = this.ctx.createGain()
          padOsc.type = 'sine'
          padOsc.frequency.setValueAtTime(profile.rootHz * 0.5, now)
          padGain.gain.setValueAtTime(0.0001, now)
          padGain.gain.linearRampToValueAtTime(0.18, now + 0.35)
          padGain.gain.exponentialRampToValueAtTime(0.0008, now + dur * 2.2)
          padOsc.connect(padGain)
          padGain.connect(zoneGain)
          padOsc.start(now)
          padOsc.stop(now + dur * 2.3)
        }
      } catch {}

      this._bgmStep++
    }

    playStep()
    this._bgmTimer = setInterval(playStep, profile.tempoMs)
  }

  _stopAllAmbient() {
    for (const handle of this._ambientHandles.values()) {
      try {
        handle.stop()
      } catch {}
    }
    this._ambientHandles.clear()
  }

  _syncAmbientHandles(targetLayers) {
    const targetSet = new Set(targetLayers)
    for (const [key, handle] of this._ambientHandles.entries()) {
      if (!targetSet.has(key)) {
        try {
          handle.stop()
        } catch {}
        this._ambientHandles.delete(key)
      }
    }
    for (const layerKey of targetLayers) {
      if (!this._ambientHandles.has(layerKey)) {
        const handle = this._startAmbientLayer(layerKey)
        if (handle) this._ambientHandles.set(layerKey, handle)
      }
    }
  }

  _startAmbientLayer(layerKey) {
    const cfg = AMBIENT_LAYERS[layerKey]
    if (!cfg || !this.ctx || !this.ambientBus || !this.noiseBuffer) return null
    const now = this.ctx.currentTime
    const layerGain = this.ctx.createGain()
    layerGain.gain.setValueAtTime(0.0001, now)
    layerGain.gain.setTargetAtTime(cfg.gainTrim, now, 0.6)
    layerGain.connect(this.ambientBus)

    const cleanups = []

    if (cfg.generator === 'rain') {
      const src = this.ctx.createBufferSource()
      src.buffer = this.noiseBuffer
      src.loop = true
      const bp = this.ctx.createBiquadFilter()
      bp.type = 'bandpass'
      bp.frequency.setValueAtTime(1150, now)
      bp.Q.setValueAtTime(0.65, now)
      src.connect(bp)
      bp.connect(layerGain)
      src.start(now)
      cleanups.push(() => {
        try { src.stop() } catch {}
      })
    } else if (cfg.generator === 'wind') {
      const src = this.ctx.createBufferSource()
      src.buffer = this.noiseBuffer
      src.loop = true
      const bp = this.ctx.createBiquadFilter()
      bp.type = 'bandpass'
      bp.frequency.setValueAtTime(340, now)
      bp.Q.setValueAtTime(2.6, now)
      const lfo = this.ctx.createOscillator()
      const lfoGain = this.ctx.createGain()
      lfo.frequency.setValueAtTime(0.11, now)
      lfoGain.gain.setValueAtTime(140, now)
      lfo.connect(lfoGain)
      lfoGain.connect(bp.frequency)
      src.connect(bp)
      bp.connect(layerGain)
      src.start(now)
      lfo.start(now)
      cleanups.push(() => {
        try { src.stop() } catch {}
        try { lfo.stop() } catch {}
      })
    } else if (cfg.generator === 'clock') {
      let tickPhase = 0
      const timer = setInterval(() => {
        if (!this.ctx || this.settings.value.muted) return
        try {
          const t = this.ctx.currentTime
          const osc = this.ctx.createOscillator()
          const g = this.ctx.createGain()
          osc.type = 'triangle'
          osc.frequency.setValueAtTime(tickPhase % 2 === 0 ? 1180 : 940, t)
          g.gain.setValueAtTime(0.001, t)
          g.gain.linearRampToValueAtTime(0.24, t + 0.003)
          g.gain.exponentialRampToValueAtTime(0.0005, t + 0.032)
          osc.connect(g)
          g.connect(layerGain)
          osc.start(t)
          osc.stop(t + 0.04)
          tickPhase++
        } catch {}
      }, 1000)
      cleanups.push(() => clearInterval(timer))
    } else {
      // 'ac', 'office', 'crime_scene': gentle filtered room air bed
      const src = this.ctx.createBufferSource()
      src.buffer = this.noiseBuffer
      src.loop = true
      const lp = this.ctx.createBiquadFilter()
      lp.type = 'lowpass'
      lp.frequency.setValueAtTime(cfg.generator === 'ac' ? 210 : 320, now)
      src.connect(lp)
      lp.connect(layerGain)
      src.start(now)
      cleanups.push(() => {
        try { src.stop() } catch {}
      })
    }

    return {
      stop: () => {
        try {
          const t = this.ctx?.currentTime || 0
          layerGain.gain.setTargetAtTime(0, t, 0.25)
        } catch {}
        setTimeout(() => {
          cleanups.forEach(fn => fn())
        }, 420)
      }
    }
  }

  playSfx(sfxKey) {
    if (!SFX_CATALOG[sfxKey]) return
    const nowMs = Date.now()
    const prevMs = this._lastSfxTime.get(sfxKey) || 0
    if (nowMs - prevMs < 55) return // subtle anti-spam guard
    this._lastSfxTime.set(sfxKey, nowMs)

    if (this.settings.value.muted || this.settings.value.masterVolume <= 0 || this.settings.value.sfxVolume <= 0) {
      return
    }
    const ctx = this._ensureContext()
    if (!ctx) return
    if (ctx.state === 'suspended') {
      ctx.resume().catch(() => {})
    }
    if (!this.sfxBus) return

    try {
      this._synthSfx(sfxKey)
    } catch {}
  }

  _tone(freq, duration = 0.09, { type = 'sine', delay = 0, gain = 0.22, slideTo = null } = {}) {
    const now = this.ctx.currentTime + delay
    const osc = this.ctx.createOscillator()
    const g = this.ctx.createGain()
    osc.type = type
    osc.frequency.setValueAtTime(freq, now)
    if (slideTo) {
      osc.frequency.exponentialRampToValueAtTime(slideTo, now + duration)
    }
    g.gain.setValueAtTime(0.0001, now)
    g.gain.linearRampToValueAtTime(gain, now + 0.008)
    g.gain.exponentialRampToValueAtTime(0.0005, now + duration)
    osc.connect(g)
    g.connect(this.sfxBus)
    osc.start(now)
    osc.stop(now + duration + 0.02)
  }

  _paperNoise(duration = 0.09, filterHz = 2200, gain = 0.14) {
    if (!this.noiseBuffer) return
    const now = this.ctx.currentTime
    const src = this.ctx.createBufferSource()
    src.buffer = this.noiseBuffer
    const bp = this.ctx.createBiquadFilter()
    bp.type = 'bandpass'
    bp.frequency.setValueAtTime(filterHz, now)
    bp.Q.setValueAtTime(1.1, now)
    const g = this.ctx.createGain()
    g.gain.setValueAtTime(0.0001, now)
    g.gain.linearRampToValueAtTime(gain, now + 0.015)
    g.gain.exponentialRampToValueAtTime(0.0005, now + duration)
    src.connect(bp)
    bp.connect(g)
    g.connect(this.sfxBus)
    src.start(now)
    src.stop(now + duration + 0.02)
  }

  _synthSfx(key) {
    switch (key) {
      case 'ui_click':
        this._tone(540, 0.045, { type: 'sine', gain: 0.12, slideTo: 420 })
        break
      case 'tab_switch':
        this._tone(480, 0.055, { type: 'triangle', gain: 0.12, slideTo: 620 })
        break
      case 'modal_open':
        this._tone(340, 0.11, { type: 'sine', gain: 0.15, slideTo: 510 })
        break
      case 'modal_close':
        this._tone(480, 0.09, { type: 'sine', gain: 0.13, slideTo: 310 })
        break
      case 'doc_open':
      case 'page_turn':
        this._paperNoise(0.11, 2400, 0.18)
        this._tone(420, 0.06, { type: 'sine', delay: 0.02, gain: 0.08 })
        break
      case 'doc_close':
        this._paperNoise(0.08, 1700, 0.14)
        break
      case 'folder_unseal':
        this._paperNoise(0.16, 2600, 0.22)
        this._tone(330, 0.12, { type: 'triangle', delay: 0.04, gain: 0.16, slideTo: 494 })
        break
      case 'evidence_pin':
        this._tone(210, 0.055, { type: 'triangle', gain: 0.22, slideTo: 120 })
        this._tone(680, 0.04, { type: 'sine', delay: 0.015, gain: 0.11 })
        break
      case 'string_link':
        this._tone(392, 0.14, { type: 'triangle', gain: 0.15, slideTo: 440 })
        break
      case 'doc_highlight':
        this._paperNoise(0.05, 3100, 0.12)
        this._tone(740, 0.08, { type: 'sine', delay: 0.02, gain: 0.11 })
        break
      case 'note_save':
      case 'note_create':
        this._tone(523.25, 0.07, { type: 'sine', gain: 0.14 })
        this._tone(659.25, 0.11, { type: 'sine', delay: 0.06, gain: 0.14 })
        break
      case 'dialog_confirm':
        this._tone(440, 0.08, { type: 'sine', gain: 0.15 })
        this._tone(587.33, 0.12, { type: 'sine', delay: 0.06, gain: 0.15 })
        break
      case 'clue_reveal':
        this._tone(440, 0.14, { type: 'sine', gain: 0.15 })
        this._tone(554.37, 0.16, { type: 'sine', delay: 0.08, gain: 0.16 })
        this._tone(659.25, 0.25, { type: 'sine', delay: 0.16, gain: 0.18 })
        break
      case 'doc_new':
        this._tone(659.25, 0.10, { type: 'sine', gain: 0.13 })
        this._tone(880.0, 0.16, { type: 'sine', delay: 0.07, gain: 0.12 })
        break
      case 'player_join':
        this._tone(523.25, 0.10, { type: 'sine', gain: 0.14 })
        this._tone(783.99, 0.18, { type: 'sine', delay: 0.09, gain: 0.14 })
        break
      case 'team_consensus':
      case 'submit_conclusion':
        this._tone(392, 0.12, { type: 'triangle', gain: 0.16 })
        this._tone(493.88, 0.14, { type: 'triangle', delay: 0.08, gain: 0.16 })
        this._tone(587.33, 0.24, { type: 'sine', delay: 0.16, gain: 0.18 })
        break
      case 'chapter_complete':
      case 'chapter_unlock':
        this._tone(329.63, 0.15, { type: 'triangle', gain: 0.18 })
        this._tone(440, 0.18, { type: 'triangle', delay: 0.1, gain: 0.18 })
        this._tone(659.25, 0.34, { type: 'sine', delay: 0.2, gain: 0.20 })
        break
      case 'case_complete':
      case 'verdict_reveal':
        this._tone(220, 0.35, { type: 'triangle', gain: 0.20 })
        this._tone(329.63, 0.38, { type: 'sine', delay: 0.12, gain: 0.18 })
        this._tone(440, 0.55, { type: 'sine', delay: 0.24, gain: 0.20 })
        break
      case 'phone_ring':
        this._tone(440, 0.14, { type: 'sine', gain: 0.14 })
        this._tone(480, 0.16, { type: 'sine', delay: 0.2, gain: 0.14 })
        break
      default:
        this._tone(500, 0.06, { type: 'sine', gain: 0.10 })
    }
  }
}

export const detectiveAudio = new DetectiveAudioManager()

export function useDetectiveAudio() {
  detectiveAudio.bindUserGestureUnlock()
  return {
    settings: readonly(detectiveAudio.settings),
    unlocked: readonly(detectiveAudio.unlocked),
    currentZone: readonly(detectiveAudio.currentZone),
    activeAmbientProfile: readonly(detectiveAudio.activeAmbientProfile),
    activeAmbientLayers: readonly(detectiveAudio.activeAmbientLayers),
    loadSettingsForPlayer: key => detectiveAudio.loadSettingsForPlayer(key),
    updateSetting: patch => detectiveAudio.updateSetting(patch),
    toggleMute: () => detectiveAudio.toggleMute(),
    unlock: () => detectiveAudio.unlock(),
    setZone: (zone, caseSummary) => detectiveAudio.setZone(zone, caseSummary),
    setCaseAmbient: (caseSummary, zone) => detectiveAudio.setCaseAmbient(caseSummary, zone),
    stopAllBackground: () => detectiveAudio.stopAllBackground(),
    playSfx: key => detectiveAudio.playSfx(key),
    AUDIO_ZONES
  }
}
