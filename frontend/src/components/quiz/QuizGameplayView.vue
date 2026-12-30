<script setup>
import { ref, computed, watch, onMounted, onUnmounted, nextTick } from 'vue'
import { VideoPlayerManager } from '../../quiz/VideoPlayerManager.js'
import { PoseDetectionService } from '../../quiz/PoseDetectionService.js'
import { AudioActivityDetectionService } from '../../quiz/AudioActivityDetectionService.js'
import { CHALLENGE_TYPES, MUSICAL_SECTION_LABELS } from '../../quiz/types.js'

const props = defineProps({
  sessionState: { type: Object, required: true },
  personalSummary: { type: Object, default: null },
  engine: { type: Object, required: true }
})

const emit = defineEmits(['exit-to-menu'])

const playerManager = new VideoPlayerManager()
const poseService = new PoseDetectionService()
const audioService = new AudioActivityDetectionService()

const playerState = ref({
  status: 'idle',
  errorMessage: '',
  volume: 80,
  muted: false,
  blindMode: false
})

const ytContainerRef = ref(null)
const mp4VideoRef = ref(null)
const monitorPreviewRef = ref(null)

const monitoringActive = ref({ camera: false, mic: false, engineType: 'idle' })
const liveSignalInfo = ref(null)
const autoAdvance = ref(false)
const shortMemoryStopped = ref(false)

let unsubPlayer = null
let autoAdvanceTimer = null

const currentQ = computed(() => props.sessionState?.currentQuestion || null)
const runtime = computed(() => props.sessionState?.questionRuntime || {})
const activeChallenge = computed(() => props.sessionState?.activeChallenge || null)
const status = computed(() => props.sessionState?.status || 'playing')
const totalQuestions = computed(() => props.sessionState?.questions?.length || 1)
const currentNumber = computed(() => (props.sessionState?.currentIndex || 0) + 1)
const progressPercent = computed(() => Math.round((currentNumber.value / totalQuestions.value) * 100))

const totalAnswered = computed(() =>
  (props.sessionState?.correctCount || 0) +
  (props.sessionState?.incorrectCount || 0) +
  (props.sessionState?.unansweredCount || 0)
)

const sessionAccuracy = computed(() => {
  if (totalAnswered.value === 0) return 0
  return Math.round(((props.sessionState?.correctCount || 0) / totalAnswered.value) * 100)
})

const isBlindMode = computed(() =>
  activeChallenge.value?.id === CHALLENGE_TYPES.BLIND_GUESS && status.value === 'playing'
)

const isShortMemory = computed(() =>
  activeChallenge.value?.id === CHALLENGE_TYPES.SHORT_MEMORY
)

const isInstrumental = computed(() =>
  activeChallenge.value?.id === CHALLENGE_TYPES.INSTRUMENT_ONLY
)

const playingStatusLabel = computed(() => {
  if (!currentQ.value) return ''
  const sec = MUSICAL_SECTION_LABELS[currentQ.value.musicalSection] || 'Segment'
  const startStr = formatSeconds(currentQ.value.clipStart)
  const endStr = formatSeconds(currentQ.value.clipStart + (isShortMemory.value ? 4 : currentQ.value.clipDuration))
  if (isBlindMode.value) return `Blind Audio Mode · Listen closely (${startStr} – ${endStr})`
  if (isShortMemory.value && shortMemoryStopped.value) return 'Playback stopped — Answer from memory!'
  if (isInstrumental.value) return `Instrumental Challenge · ${sec} (${startStr} – ${endStr})`
  return `Playing · ${sec} clip (${startStr} – ${endStr})`
})

function formatSeconds(s) {
  const sec = Math.max(0, Math.floor(Number(s) || 0))
  const m = Math.floor(sec / 60)
  const rem = sec % 60
  return `${m}:${String(rem).padStart(2, '0')}`
}

async function mountQuestionMedia() {
  if (!currentQ.value || status.value !== 'playing') return
  shortMemoryStopped.value = false
  await nextTick()

  const song = currentQ.value.songSnapshot
  const useInstrumental = isInstrumental.value && song?.instrumentalUrl
  const mediaUrl = useInstrumental ? song.instrumentalUrl : song?.videoUrl
  const sourceType = useInstrumental ? 'mp4' : (song?.videoSourceType || 'youtube')
  const duration = isShortMemory.value ? 4 : currentQ.value.clipDuration

  await playerManager.loadAndPlay({
    containerEl: ytContainerRef.value,
    videoEl: mp4VideoRef.value,
    url: mediaUrl,
    sourceType,
    clipStart: currentQ.value.clipStart,
    clipDuration: duration,
    blindMode: isBlindMode.value,
    onSegmentEnd: () => {
      if (isShortMemory.value) shortMemoryStopped.value = true
    }
  })

  // Start countdown timer (Engine prevents duplicate timers)
  props.engine.startTimer()
  await startRequiredDetectors()
}

async function startRequiredDetectors() {
  stopDetectors()
  const ch = activeChallenge.value
  if (!ch || status.value !== 'playing') return

  const needsCam = [
    CHALLENGE_TYPES.NO_DANCING,
    CHALLENGE_TYPES.STILL_MODE,
    CHALLENGE_TYPES.POKER_FACE,
    CHALLENGE_TYPES.HARDCORE
  ].includes(ch.id)

  const needsMic = [
    CHALLENGE_TYPES.NO_SINGING,
    CHALLENGE_TYPES.HARDCORE
  ].includes(ch.id)

  if (needsCam && props.sessionState?.config?.permissions?.cameraEnabled) {
    const mode = ch.id === CHALLENGE_TYPES.HARDCORE ? 'NO_DANCING' : ch.id
    const res = await poseService.startMonitoring({
      mode,
      previewVideoEl: monitorPreviewRef.value,
      onSignal: (sig) => {
        liveSignalInfo.value = sig
        props.engine.ingestDetectorSignal(sig)
      }
    })
    if (res.started) {
      monitoringActive.value.camera = true
      monitoringActive.value.engineType = res.engineType
    }
  }

  if (needsMic && props.sessionState?.config?.permissions?.microphoneEnabled) {
    const res = await audioService.startMonitoring({
      onSignal: (sig) => {
        liveSignalInfo.value = sig
        props.engine.ingestDetectorSignal(sig)
      }
    })
    if (res.started) {
      monitoringActive.value.mic = true
    }
  }
}

function stopDetectors() {
  poseService.stopMonitoring({ keepStream: true })
  audioService.stopMonitoring({ keepStream: true })
  monitoringActive.value = { camera: false, mic: false, engineType: 'idle' }
  liveSignalInfo.value = null
}

function disableActiveMonitoring() {
  poseService.stopMonitoring({ keepStream: false })
  audioService.stopMonitoring({ keepStream: false })
  monitoringActive.value = { camera: false, mic: false, engineType: 'idle' }
}

watch(
  () => [props.sessionState?.currentIndex, props.sessionState?.status],
  async ([idx, st], [prevIdx, prevSt]) => {
    if (autoAdvanceTimer) {
      clearTimeout(autoAdvanceTimer)
      autoAdvanceTimer = null
    }

    if (st === 'playing' && (idx !== prevIdx || prevSt !== 'playing')) {
      await mountQuestionMedia()
    } else if (st === 'question_feedback') {
      stopDetectors()
      if (autoAdvance.value) {
        autoAdvanceTimer = setTimeout(() => {
          handleNextQuestion()
        }, 2800)
      }
    } else if (st === 'paused' || st === 'challenge_intro' || st === 'finished') {
      playerManager.pause()
      stopDetectors()
    }
  },
  { immediate: true }
)

function handleAnswerSelect(choice) {
  if (runtime.value.locked || status.value !== 'playing') return
  props.engine.submitAnswer(choice)
}

function handleNextQuestion() {
  if (autoAdvanceTimer) {
    clearTimeout(autoAdvanceTimer)
    autoAdvanceTimer = null
  }
  playerManager.cleanup()
  props.engine.nextQuestion()
}

function handleStartChallenge() {
  props.engine.startActiveChallenge()
}

function handleSwapChallenge() {
  props.engine.handleMissingChallengePermission()
}

function handlePauseToggle() {
  if (status.value === 'paused') {
    props.engine.resumeFromPause()
    if (props.sessionState?.status === 'playing') {
      playerManager.resume(runtime.value.timeRemaining)
      props.engine.startTimer()
    }
  } else {
    props.engine.pauseSession()
  }
}

function handleKeydown(e) {
  if (status.value !== 'playing' || runtime.value.locked) {
    if (status.value === 'question_feedback' && (e.key === 'Enter' || e.key === ' ')) {
      e.preventDefault()
      handleNextQuestion()
    }
    return
  }
  const map = { '1': 0, '2': 1, '3': 2, '4': 3, a: 0, b: 1, c: 2, d: 3 }
  const idx = map[e.key.toLowerCase()]
  if (idx !== undefined && currentQ.value?.choices?.[idx]) {
    const choice = currentQ.value.choices[idx]
    if (!runtime.value.eliminatedChoices?.includes(choice)) {
      handleAnswerSelect(choice)
    }
  }
}

function getProgressTileClass(index) {
  const res = props.sessionState.results[index]
  const isSpecial = Boolean(props.sessionState.challengeSchedule[index])
  const classes = []
  if (index === props.sessionState.currentIndex) classes.push('current')
  else if (res?.status === 'correct') classes.push('correct')
  else if (res?.status === 'incorrect' || res?.status === 'unanswered') classes.push('incorrect')
  else classes.push('upcoming')
  if (isSpecial) classes.push('special')
  return classes
}

function getChoiceClass(choice) {
  if (runtime.value.eliminatedChoices?.includes(choice)) return 'eliminated'
  if (!runtime.value.locked) return ''
  if (choice === currentQ.value?.correctAnswer) return 'correct'
  if (choice === runtime.value.selectedAnswer) return 'incorrect'
  return 'dimmed'
}

onMounted(() => {
  unsubPlayer = playerManager.subscribe((s) => { playerState.value = s })
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  if (autoAdvanceTimer) clearTimeout(autoAdvanceTimer)
  unsubPlayer?.()
  playerManager.cleanup()
  disableActiveMonitoring()
  props.engine.stopTimer()
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div class="aq-play-shell">
    <!-- HEADER BAR (Matches Reference Image 1) -->
    <header class="aq-play-header">
      <div class="aq-header-left">
        <span class="aq-jp-title">曲当てクイズ</span>
        <span class="aq-en-subtitle">ANIME MUSIC QUIZ</span>
        <span v-if="sessionState.isPracticeMode" class="aq-badge aq-badge-pink">PRACTICE MODE</span>
      </div>

      <div class="aq-header-right">
        <button class="aq-header-btn" @click="handlePauseToggle">
          {{ status === 'paused' ? '▶ Resume' : '⏸ Pause' }}
        </button>
        <button class="aq-header-btn" @click="$emit('exit-to-menu')">Menu</button>
        <div class="aq-q-counter">Q {{ currentNumber }} / {{ totalQuestions }}</div>
        <div class="aq-timer-display" :class="{ urgent: (runtime.timeRemaining || 0) <= 5 }">
          {{ runtime.timeRemaining || 0 }}s
        </div>
      </div>

      <!-- Glowing Pink/Purple Bottom Progress Bar -->
      <div class="aq-header-progress-track">
        <div class="aq-header-progress-fill" :style="{ width: progressPercent + '%' }"></div>
      </div>
    </header>

    <!-- MAIN 3-COLUMN ARENA -->
    <div class="aq-arena-grid">
      <!-- LEFT SIDEBAR: SCORE, STREAK, CORRECT, HINTS -->
      <aside class="aq-left-sidebar">
        <div class="aq-panel aq-score-card">
          <div class="aq-panel-label">SCORE</div>
          <div class="aq-score-value">{{ (sessionState.quizScore || 0).toLocaleString() }}</div>
          <div class="aq-score-sub">current quiz points</div>
          <div v-if="sessionState.challengeBonusTotal > 0" class="aq-challenge-bonus-pill">
            ⚡ +{{ sessionState.challengeBonusTotal.toLocaleString() }} Challenge Bonus
          </div>
        </div>

        <div class="aq-mini-pair">
          <div class="aq-panel aq-mini-box">
            <div class="aq-panel-label">STREAK</div>
            <div class="aq-mini-val">{{ sessionState.streak || 0 }}</div>
          </div>
          <div class="aq-panel aq-mini-box">
            <div class="aq-panel-label">CORRECT</div>
            <div class="aq-mini-val">{{ sessionState.correctCount || 0 }}/{{ totalAnswered }}</div>
          </div>
        </div>

        <div class="aq-side-bar-track">
          <div class="aq-side-bar-fill" :style="{ width: sessionAccuracy + '%' }"></div>
        </div>

        <div class="aq-hints-section">
          <div class="aq-panel-label" style="margin-bottom: 8px;">HINTS</div>

          <button
            class="aq-hint-card"
            :disabled="runtime.locked || status !== 'playing' || (runtime.eliminatedChoices?.length > 0) || sessionState.hintsRemaining.fiftyFifty <= 0"
            @click="engine.useFiftyFiftyHint()"
          >
            <div class="aq-hint-top">
              <strong>50:50</strong>
              <span class="aq-hint-count">{{ sessionState.hintsRemaining.fiftyFifty }} left</span>
            </div>
            <small>Remove 2 wrong answers (-35% speed bonus)</small>
          </button>

          <button
            class="aq-hint-card"
            :disabled="runtime.locked || status !== 'playing' || runtime.lyricsHintRevealed || sessionState.hintsRemaining.lyricsHint <= 0"
            @click="engine.useLyricsHint()"
          >
            <div class="aq-hint-top">
              <strong>LYRICS HINT</strong>
              <span class="aq-hint-count">{{ sessionState.hintsRemaining.lyricsHint }} left</span>
            </div>
            <small>Reveal a song clue (-35% speed bonus)</small>
          </button>
        </div>

        <!-- Live Hardware Monitoring Indicator -->
        <div v-if="monitoringActive.camera || monitoringActive.mic" class="aq-panel aq-monitor-panel">
          <div class="aq-monitor-head">
            <span class="aq-rec-dot"></span>
            <strong>LOCAL SENSOR ACTIVE</strong>
          </div>
          <p class="aq-muted" style="font-size: 11px; margin: 4px 0 8px;">
            {{ monitoringActive.camera ? `Camera (${monitoringActive.engineType})` : '' }}
            {{ monitoringActive.camera && monitoringActive.mic ? ' · ' : '' }}
            {{ monitoringActive.mic ? 'Microphone' : '' }}
          </p>
          <video v-show="monitoringActive.camera" ref="monitorPreviewRef" class="aq-cam-pip" muted playsinline></video>
          <div v-if="liveSignalInfo" class="aq-signal-meter">
            <span>Confidence: {{ Math.round((liveSignalInfo.confidence || 0) * 100) }}%</span>
            <small>{{ liveSignalInfo.detail }}</small>
          </div>
          <button class="aq-btn aq-btn-ghost aq-btn-xs" @click="disableActiveMonitoring">
            Disable Monitoring
          </button>
        </div>
      </aside>

      <!-- CENTER AREA: LARGE 16:9 VIDEO PLAYER + QUESTION + 2x2 ANSWERS -->
      <main class="aq-center-stage">
        <!-- Challenge Active Badge -->
        <div v-if="activeChallenge" class="aq-active-challenge-banner">
          <span>{{ activeChallenge.icon }} <b>SPECIAL CHALLENGE: {{ activeChallenge.name }}</b></span>
          <span>Bonus: +{{ activeChallenge.bonusPoints }} pts</span>
        </div>

        <!-- 16:9 Video Player Container -->
        <div class="aq-video-frame">
          <!-- YouTube Container -->
          <div
            v-show="currentQ?.songSnapshot?.videoSourceType === 'youtube' && !isBlindMode && playerState.status !== 'error'"
            ref="ytContainerRef"
            class="aq-media-layer"
          ></div>

          <!-- Direct MP4/WebM Video Element -->
          <video
            v-show="(currentQ?.songSnapshot?.videoSourceType !== 'youtube' || isInstrumental) && !isBlindMode && playerState.status !== 'error'"
            ref="mp4VideoRef"
            class="aq-media-layer"
            playsinline
          ></video>

          <!-- Blind Guess Neutral Audio Interface -->
          <div v-if="isBlindMode" class="aq-blind-overlay">
            <div class="aq-eq-bars">
              <span v-for="n in 16" :key="n" :style="{ animationDelay: (n * 0.08) + 's' }"></span>
            </div>
            <h3>🙈 BLIND GUESS MODE</h3>
            <p>Video is hidden — listen carefully to the audio clip!</p>
          </div>

          <!-- Loading Overlay -->
          <div v-if="playerState.status === 'loading'" class="aq-player-state-overlay">
            <div class="aq-spinner"></div>
            <p>Loading anime music video clip...</p>
          </div>

          <!-- Short Memory Stopped State -->
          <div v-if="isShortMemory && shortMemoryStopped && !isBlindMode" class="aq-player-state-overlay">
            <div style="font-size: 36px;">🧠</div>
            <h3>Clip Finished!</h3>
            <p>Identify the song from memory before the timer runs out.</p>
          </div>

          <!-- Video Playback Error / Fallback State (Never substitutes static image) -->
          <div v-if="playerState.status === 'error'" class="aq-player-error-overlay">
            <div style="font-size: 30px;">⚠</div>
            <h3>Video Playback Unavailable</h3>
            <p>{{ playerState.errorMessage }}</p>
            <div class="aq-error-actions">
              <button class="aq-btn aq-btn-secondary" @click="mountQuestionMedia">↻ Retry Video</button>
              <a
                v-if="currentQ?.songSnapshot?.videoUrl"
                :href="currentQ.songSnapshot.videoUrl"
                target="_blank"
                rel="noopener noreferrer"
                class="aq-btn aq-btn-ghost"
              >
                ↗ Open Source Video
              </a>
            </div>
          </div>

          <!-- Video Bottom Control & Status Overlay -->
          <div class="aq-video-status-bar">
            <div class="aq-status-left">
              <span>▶ {{ playingStatusLabel }}</span>
            </div>
            <div class="aq-status-right">
              <span class="aq-diff-badge" :class="'diff-' + (currentQ?.questionDifficultyLevel || 'Normal').toLowerCase()">
                {{ currentQ?.questionDifficultyLevel }} ({{ currentQ?.questionDifficulty }})
              </span>
              <button class="aq-icon-btn" @click="playerManager.toggleMute()">
                {{ playerState.muted ? '🔇' : '🔊' }}
              </button>
              <input
                type="range"
                min="0"
                max="100"
                :value="playerState.volume"
                class="aq-vol-slider"
                @input="playerManager.setVolume($event.target.value)"
              />
              <button
                v-if="runtime.locked || playerState.status === 'paused' || playerState.status === 'ended'"
                class="aq-icon-btn"
                title="Replay clip"
                @click="playerManager.replaySegment()"
              >
                ↻
              </button>
            </div>
          </div>
        </div>

        <!-- Lyrics Hint Reveal -->
        <div v-if="runtime.lyricsHintRevealed && currentQ" class="aq-lyrics-clue-box">
          <span>💬 <b>Lyrics / Clue:</b> {{ currentQ.lyricsHint }}</span>
        </div>

        <!-- Question Text -->
        <div v-if="currentQ" class="aq-question-heading">
          <span class="aq-q-type-tag">{{ currentQ.questionType }} QUIZ</span>
          <h2>{{ currentQ.prompt }}</h2>
        </div>

        <!-- 2-Column, 2-Row Answer Grid -->
        <div v-if="currentQ" class="aq-answers-grid">
          <button
            v-for="(choice, idx) in currentQ.choices"
            :key="choice"
            class="aq-answer-btn"
            :class="getChoiceClass(choice)"
            :disabled="runtime.locked || runtime.eliminatedChoices?.includes(choice) || status !== 'playing'"
            @click="handleAnswerSelect(choice)"
          >
            <span class="aq-letter-badge">{{ ['A', 'B', 'C', 'D'][idx] }}</span>
            <span class="aq-choice-label">{{ choice }}</span>
          </button>
        </div>

        <!-- Post-Answer Feedback & Next Bar -->
        <div v-if="status === 'question_feedback' && runtime.lastOutcome" class="aq-feedback-bar" :class="runtime.lastOutcome.status">
          <div class="aq-feedback-info">
            <div class="aq-feedback-title">
              <span v-if="runtime.lastOutcome.status === 'correct'">
                ✓ Correct! +{{ runtime.lastOutcome.points.totalQuizPoints }} pts
                <small>(Base {{ runtime.lastOutcome.points.basePoints }} + Speed {{ runtime.lastOutcome.points.speedBonus }})</small>
              </span>
              <span v-else-if="runtime.lastOutcome.status === 'unanswered'">
                ⏱ Time Up! Answer: {{ runtime.lastOutcome.correctAnswer }}
              </span>
              <span v-else>
                ✕ Incorrect — Correct: {{ runtime.lastOutcome.correctAnswer }}
              </span>
            </div>
            <div class="aq-feedback-song-meta">
              🎵 <b>{{ runtime.lastOutcome.song.title }}</b> · {{ runtime.lastOutcome.song.animeTitle }} · {{ runtime.lastOutcome.song.artist }} ({{ runtime.lastOutcome.song.category }})
            </div>
            <div v-if="runtime.lastOutcome.challenge" class="aq-feedback-challenge-line" :class="{ failed: runtime.lastOutcome.challenge.violated || !runtime.lastOutcome.challenge.passed }">
              {{ runtime.lastOutcome.challenge.icon }} {{ runtime.lastOutcome.challenge.reason }}
            </div>
          </div>

          <div class="aq-feedback-actions">
            <label class="aq-auto-toggle">
              <input v-model="autoAdvance" type="checkbox" /> Auto-next
            </label>
            <button class="aq-btn aq-btn-primary" @click="handleNextQuestion">
              {{ currentNumber >= totalQuestions ? 'Finish & View Results →' : 'Next Question →' }}
            </button>
          </div>
        </div>
      </main>

      <!-- RIGHT SIDEBAR: QUESTION PROGRESS GRID & PERSONAL STATS -->
      <aside class="aq-right-sidebar">
        <div class="aq-panel">
          <div class="aq-panel-head-row">
            <span class="aq-panel-label">PROGRESS</span>
            <span class="aq-muted" style="font-size: 11px;">{{ currentNumber }}/{{ totalQuestions }}</span>
          </div>
          <div class="aq-progress-grid">
            <div
              v-for="(q, idx) in sessionState.questions"
              :key="q.questionId"
              class="aq-progress-cell"
              :class="getProgressTileClass(idx)"
              :title="`Q${idx + 1}${sessionState.challengeSchedule[idx] ? ' · Special: ' + sessionState.challengeSchedule[idx].name : ''}`"
            >
              <span>{{ idx + 1 }}</span>
              <i v-if="sessionState.challengeSchedule[idx]" class="aq-special-dot">⚡</i>
            </div>
          </div>
          <div class="aq-progress-legend">
            <span><i class="dot current"></i> Current</span>
            <span><i class="dot correct"></i> Correct</span>
            <span><i class="dot incorrect"></i> Missed</span>
            <span>⚡ Challenge</span>
          </div>
        </div>

        <div class="aq-panel">
          <div class="aq-panel-label" style="margin-bottom: 10px;">PERSONAL STATS</div>
          <div class="aq-personal-list">
            <div class="aq-personal-row">
              <span>🏆 Personal Best</span>
              <b>{{ (personalSummary?.personalBest?.highestSessionScore || 0).toLocaleString() }}</b>
            </div>
            <div class="aq-personal-row">
              <span>✓ Total Correct</span>
              <b>{{ personalSummary?.lifetime?.totalCorrect || 0 }}</b>
            </div>
            <div class="aq-personal-row">
              <span>🎯 Accuracy</span>
              <b>{{ personalSummary?.lifetime?.accuracy || 0 }}%</b>
            </div>
            <div class="aq-personal-row">
              <span>🔥 Best Streak</span>
              <b>{{ personalSummary?.personalBest?.bestStreak || 0 }}</b>
            </div>
            <div class="aq-personal-row">
              <span>⏱ Avg Response</span>
              <b>{{ personalSummary?.lifetime?.averageResponseTime || 0 }}s</b>
            </div>
          </div>
        </div>
      </aside>
    </div>

    <!-- PRE-CHALLENGE FULLSCREEN TRANSITION MODAL -->
    <div v-if="status === 'challenge_intro' && activeChallenge" class="aq-fullscreen-modal">
      <div class="aq-challenge-modal-card">
        <div class="aq-challenge-pill">{{ activeChallenge.tier }} CHALLENGE · +{{ activeChallenge.bonusPoints }} BONUS PTS</div>
        <div class="aq-challenge-big-icon">{{ activeChallenge.icon }}</div>
        <h2>{{ activeChallenge.name }}</h2>
        <p class="aq-challenge-summary">{{ activeChallenge.summary }}</p>

        <ul class="aq-challenge-rules">
          <li v-for="rule in activeChallenge.rules" :key="rule">{{ rule }}</li>
        </ul>

        <div v-if="activeChallenge.requiresMic || activeChallenge.requiresCamera" class="aq-perm-notice">
          <strong>Device Monitoring:</strong>
          <span>
            {{ activeChallenge.requiresMic ? 'Microphone' : '' }}
            {{ activeChallenge.requiresMic && activeChallenge.requiresCamera ? ' & ' : '' }}
            {{ activeChallenge.requiresCamera ? 'Camera' : '' }}
            processed locally only. AI detection is probabilistic.
          </span>
        </div>

        <div class="aq-challenge-modal-actions">
          <button class="aq-btn aq-btn-primary aq-btn-lg" @click="handleStartChallenge">
            ⚡ Start Challenge
          </button>
          <button class="aq-btn aq-btn-ghost" @click="handleSwapChallenge">
            Swap Challenge (No Camera/Mic)
          </button>
        </div>
      </div>
    </div>

    <!-- PAUSE OVERLAY -->
    <div v-if="status === 'paused'" class="aq-fullscreen-modal">
      <div class="aq-challenge-modal-card" style="max-width: 460px;">
        <div style="font-size: 42px;">⏸</div>
        <h2>Session Paused</h2>
        <p class="aq-muted">Your progress, score, streak, and statistics are saved locally. You can resume anytime—even after refreshing.</p>
        <div class="aq-challenge-modal-actions">
          <button class="aq-btn aq-btn-primary aq-btn-lg" @click="handlePauseToggle">▶ Resume Quiz</button>
          <button class="aq-btn aq-btn-ghost" @click="$emit('exit-to-menu')">Save & Return to Menu</button>
        </div>
      </div>
    </div>
  </div>
</template>
