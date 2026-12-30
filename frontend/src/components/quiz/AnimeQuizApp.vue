<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { QuizEngine } from '../../quiz/QuizEngine.js'
import { PoseDetectionService } from '../../quiz/PoseDetectionService.js'
import { AudioActivityDetectionService } from '../../quiz/AudioActivityDetectionService.js'
import QuizHomeView from './QuizHomeView.vue'
import QuizGameplayView from './QuizGameplayView.vue'
import QuizResultView from './QuizResultView.vue'
import QuizReviewView from './QuizReviewView.vue'
import QuizDatabaseView from './QuizDatabaseView.vue'
import QuizStatsView from './QuizStatsView.vue'

const emit = defineEmits(['open-legacy-tournament'])

const engine = new QuizEngine()
const view = ref('home') // 'home' | 'play' | 'result' | 'review' | 'database' | 'stats'
const sessionState = ref(null)
const lastSummary = ref(null)
const songs = ref(engine.songDatabase.getAll())
const personalSummary = ref(engine.statisticsService.getSummary())
const savedSession = ref(engine.persistenceService.loadSession())
const micPermission = ref('prompt')
const cameraPermission = ref('prompt')
const lastUsedConfig = ref(null)

let unsubEngine = null

function refreshSnapshots() {
  songs.value = engine.songDatabase.getAll()
  personalSummary.value = engine.statisticsService.getSummary()
  savedSession.value = engine.persistenceService.loadSession()
}

const availableSongsCount = computed(() =>
  songs.value.filter((s) => s.availabilityStatus !== 'unavailable' && s.videoUrl).length
)

async function handleRequestMic(cb) {
  const svc = new AudioActivityDetectionService()
  const res = await svc.requestPermission()
  svc.stopMonitoring({ keepStream: false })
  micPermission.value = res.granted ? 'granted' : 'denied'
  cb?.(res.granted)
}

async function handleRequestCamera(cb) {
  const svc = new PoseDetectionService()
  const res = await svc.requestPermission()
  svc.stopMonitoring({ keepStream: false })
  cameraPermission.value = res.granted ? 'granted' : 'denied'
  cb?.(res.granted)
}

function handleStartSession(config) {
  lastUsedConfig.value = config
  engine.startSession(config)
  view.value = 'play'
}

function handleResumeSession() {
  const restored = engine.restoreSession()
  if (restored) {
    view.value = 'play'
  }
}

function handleDiscardSession() {
  engine.abandonSession()
  refreshSnapshots()
}

function handlePracticeMissed(missedSongs) {
  if (!missedSongs || missedSongs.length === 0) return
  engine.startSession(
    {
      ...(lastUsedConfig.value || {}),
      questionCount: missedSongs.length,
      challengePreset: 'off'
    },
    { practiceSongs: missedSongs }
  )
  view.value = 'play'
}

function handleExitToMenu() {
  engine.stopTimer()
  refreshSnapshots()
  view.value = 'home'
}

function handleAddSong(data) {
  engine.songDatabase.addSong(data)
  refreshSnapshots()
}

function handleUpdateSong(id, data) {
  engine.songDatabase.updateSong(id, data)
  refreshSnapshots()
}

function handleRemoveSong(id) {
  engine.songDatabase.removeSong(id)
  refreshSnapshots()
}

function handleImportSongs(data) {
  engine.songDatabase.importSongs(data)
  refreshSnapshots()
}

function handleResetSongs() {
  engine.songDatabase.resetToDefaults()
  refreshSnapshots()
}

function handleResetStats() {
  engine.statisticsService.resetAll()
  engine.difficultyService.resetPersonalHistory()
  refreshSnapshots()
}

onMounted(() => {
  unsubEngine = engine.subscribe((state) => {
    sessionState.value = state
    personalSummary.value = engine.statisticsService.getSummary()
    if (state?.status === 'finished' && state.summary) {
      lastSummary.value = state.summary
      view.value = 'result'
      refreshSnapshots()
    }
  })

  // Auto-detect if user refreshed during an active session
  if (savedSession.value) {
    const restored = engine.restoreSession()
    if (restored) {
      view.value = 'play'
    }
  }
})

onUnmounted(() => {
  unsubEngine?.()
  engine.stopTimer()
})
</script>

<template>
  <div class="aq-app-root">
    <!-- Persistent Anime Illustration Background + Dark Overlay -->
    <div class="aq-bg-layer" aria-hidden="true"></div>
    <div class="aq-bg-overlay" aria-hidden="true"></div>

    <div class="aq-foreground">
      <!-- Top Utility Navigation (hidden during gameplay to match Reference Image 1 cleanly) -->
      <nav v-if="view !== 'play'" class="aq-top-nav">
        <div class="aq-brand" @click="view = 'home'">
          <span class="aq-jp-title">曲当てクイズ</span>
          <span class="aq-brand-sep">·</span>
          <span class="aq-brand-sub">ANIME MUSIC QUIZ</span>
        </div>

        <div class="aq-nav-links">
          <button class="aq-nav-pill" :class="{ active: view === 'home' }" @click="view = 'home'">⌂ Play Setup</button>
          <button
            v-if="sessionState && sessionState.status !== 'finished'"
            class="aq-nav-pill"
            @click="view = 'play'"
          >
            ▶ Active Quiz
          </button>
          <button class="aq-nav-pill" :class="{ active: view === 'database' }" @click="view = 'database'">
            🎵 Song Database
          </button>
          <button class="aq-nav-pill" :class="{ active: view === 'stats' }" @click="view = 'stats'">
            📊 Stats & Collection
          </button>
          <button class="aq-nav-pill aq-nav-subtle" @click="$emit('open-legacy-tournament')">
            🏆 Tournament Mode
          </button>
        </div>
      </nav>

      <!-- Views -->
      <QuizHomeView
        v-if="view === 'home'"
        :songs-count="songs.length"
        :available-songs-count="availableSongsCount"
        :saved-session="savedSession"
        :personal-summary="personalSummary"
        :mic-permission="micPermission"
        :camera-permission="cameraPermission"
        @start-session="handleStartSession"
        @resume-session="handleResumeSession"
        @discard-session="handleDiscardSession"
        @request-mic="handleRequestMic"
        @request-camera="handleRequestCamera"
        @navigate="(v) => view = v"
      />

      <QuizGameplayView
        v-else-if="view === 'play' && sessionState"
        :session-state="sessionState"
        :personal-summary="personalSummary"
        :engine="engine"
        @exit-to-menu="handleExitToMenu"
      />

      <QuizResultView
        v-else-if="view === 'result' && lastSummary"
        :summary="lastSummary"
        @play-again="handleStartSession(lastUsedConfig || {})"
        @review-incorrect="view = 'review'"
        @back-to-menu="handleExitToMenu"
      />

      <QuizReviewView
        v-else-if="view === 'review' && lastSummary"
        :incorrect-questions="lastSummary.incorrectQuestions || []"
        @practice-missed="handlePracticeMissed"
        @back="view = 'result'"
      />

      <QuizDatabaseView
        v-else-if="view === 'database'"
        :songs="songs"
        @add-song="handleAddSong"
        @update-song="handleUpdateSong"
        @remove-song="handleRemoveSong"
        @import-songs="handleImportSongs"
        @reset-songs="handleResetSongs"
        @back="view = 'home'"
      />

      <QuizStatsView
        v-else-if="view === 'stats'"
        :summary="personalSummary"
        @practice-songs="handlePracticeMissed"
        @reset-stats="handleResetStats"
        @back="view = 'home'"
      />
    </div>
  </div>
</template>
