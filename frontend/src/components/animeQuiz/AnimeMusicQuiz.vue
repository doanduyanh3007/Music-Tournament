<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { MediaCatalog } from '../../animeQuiz/mediaCatalog.js'
import { DifficultyEvaluationService } from '../../animeQuiz/DifficultyEvaluationService.js'
import { MusicStructureAnalyzer } from '../../animeQuiz/MusicStructureAnalyzer.js'
import { PersistenceService } from '../../animeQuiz/PersistenceService.js'
import { QuizEngine, SESSION_STATES } from '../../animeQuiz/QuizEngine.js'
import QuizHomeView from './QuizHomeView.vue'
import QuizGameplayView from './QuizGameplayView.vue'
import QuizStagePreview from './QuizStagePreview.vue'
import QuizResultView from './QuizResultView.vue'

const catalog = new MediaCatalog()
const difficultyService = new DifficultyEvaluationService()
const structureAnalyzer = new MusicStructureAnalyzer()
const persistenceService = new PersistenceService()
const engine = new QuizEngine({
  mediaCatalog: catalog,
  difficultyService,
  structureAnalyzer,
  persistenceService
})

const records = ref(catalog.getAll())
const personalStats = ref(persistenceService.getStatsSummary())
const savedSession = ref(persistenceService.loadActiveSession())
const sessionState = ref(null)
const reviewSummary = ref(null)
const activeView = ref('home') // 'home' | 'play' | 'result' | 'review_past' | 'stage'
const fullBleed = ref(false)
const selectedRecord = ref(null)
const lastQuizConfig = ref(null)

let unsubEngine = null

const playableRecords = computed(() => {
  void records.value
  return catalog.getPlayableForNormalGameplay()
})

const headerQuestionLabel = computed(() => {
  if (activeView.value === 'play' && sessionState.value) {
    return `Q ${(sessionState.value.currentIndex || 0) + 1} / ${sessionState.value.questions?.length || 0}`
  }
  if (activeView.value === 'result' && sessionState.value?.summary) {
    return `${sessionState.value.summary.totalQuestions} / ${sessionState.value.summary.totalQuestions}`
  }
  return `Q 1 / ${lastQuizConfig.value?.questionCount || 20}`
})

const headerTimerLabel = computed(() => {
  if (activeView.value === 'play' && sessionState.value?.runtime) {
    return `${sessionState.value.runtime.timeRemaining}s`
  }
  return `${lastQuizConfig.value?.answerTimeSeconds || 30}s`
})

const headerProgressPercent = computed(() => {
  if (activeView.value === 'play' && sessionState.value?.questions?.length) {
    return Math.round(((sessionState.value.currentIndex + 1) / sessionState.value.questions.length) * 100)
  }
  if (activeView.value === 'result') return 100
  return 5
})

function refreshSnapshots() {
  records.value = catalog.getAll()
  personalStats.value = persistenceService.getStatsSummary()
  savedSession.value = persistenceService.loadActiveSession()
}

function validateSessionConfig(cfg) {
  return engine.validateSettings(cfg)
}

function handleStartQuiz(config) {
  lastQuizConfig.value = config
  engine.startSession(config)
  refreshSnapshots()
  activeView.value = 'play'
}

function handleResumeSession() {
  const restored = engine.restoreSavedSession()
  if (restored) {
    lastQuizConfig.value = restored.config
    activeView.value = 'play'
  }
}

function handleDiscardSession() {
  engine.discardSavedSession()
  refreshSnapshots()
}

function handlePlayAgain() {
  if (!lastQuizConfig.value) {
    activeView.value = 'home'
    return
  }
  engine.startSession(lastQuizConfig.value)
  refreshSnapshots()
  activeView.value = 'play'
}

function handlePracticeMissed(missedOutcomes) {
  const fromSession = (missedOutcomes || [])
    .map((o) => sessionState.value?.questions?.find((q) => q.questionId === o.questionId))
    .filter(Boolean)

  // Support practicing missed songs from persisted past sessions too
  const practiceQuestions = fromSession.length > 0
    ? fromSession
    : (missedOutcomes || [])
        .map((o, i) => {
          const song = catalog.getById(o.songId) || o.song
          if (!song?.videoUrl) return null
          return {
            questionId: o.questionId || `practice-${i}-${song.id}`,
            questionNumber: i + 1,
            questionKey: `${song.id}:SONG`,
            questionType: 'SONG',
            prompt: 'Which anime song is playing?',
            songId: song.id,
            songSnapshot: song,
            choices: o.choices?.length === 4 ? o.choices : null,
            correctAnswer: o.correctAnswer || song.title,
            clipStart: song.clipStart || 0,
            clipDuration: song.clipDuration || 20,
            segments: song.segments || [{ start: song.clipStart || 0, duration: song.clipDuration || 20, label: song.musicalSection || 'CHORUS' }],
            musicalSection: song.musicalSection || 'CHORUS',
            lyricsHint: song.lyricsHint || '',
            hasLyricsHint: Boolean(song.lyricsHint),
            questionDifficulty: o.difficultyScore || 50,
            questionDifficultyLevel: o.difficultyLevel || 'Normal'
          }
        })
        .filter((q) => q && q.choices)

  if (practiceQuestions.length === 0) return
  engine.startSession(lastQuizConfig.value || {}, { practiceQuestions })
  activeView.value = 'play'
}

function handleExitHome() {
  engine.exitSession()
  refreshSnapshots()
  activeView.value = 'home'
}

function handleAddSource(input) {
  const created = catalog.addUserSource(input)
  refreshSnapshots()
  selectedRecord.value = created
}

function handleConfirmYouTube(id, payload) {
  const updated = catalog.confirmYouTubeSource(id, payload)
  refreshSnapshots()
  if (selectedRecord.value?.id === id) selectedRecord.value = updated
}

function handleImportBatch(items, done) {
  const res = catalog.importCandidatesBatch(items)
  refreshSnapshots()
  done?.(res)
}

function handleUpdateSource(id, updates) {
  const updated = catalog.updateRecord(id, updates)
  refreshSnapshots()
  if (selectedRecord.value?.id === id) selectedRecord.value = updated
}

function handleRemoveSource(id) {
  catalog.remove(id)
  if (selectedRecord.value?.id === id) selectedRecord.value = null
  refreshSnapshots()
}

function handleVerifyDemo(id) {
  catalog.updateAvailability(id, 'available', true)
  refreshSnapshots()
}

function handleMarkUnavailable(id) {
  if (!id) return
  catalog.updateAvailability(id, 'unavailable')
  refreshSnapshots()
}

async function handleSyncLibrary(done) {
  try {
    const res = await catalog.syncFromExistingLibrary()
    refreshSnapshots()
    done?.(res, null)
  } catch (err) {
    done?.(null, err?.message || 'Library sync unavailable.')
  }
}

function handleImportJson(text) {
  catalog.importJson(text)
  refreshSnapshots()
}

function handleExportJson() {
  const blob = new Blob([catalog.exportJson()], { type: 'application/json' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'anime-music-quiz-catalog.json'
  a.click()
  URL.revokeObjectURL(url)
}

function handleTestInStage(item) {
  selectedRecord.value = item
  activeView.value = 'stage'
}

function handleReviewLastSession(pastSummary) {
  reviewSummary.value = pastSummary
  activeView.value = 'review_past'
}

onMounted(() => {
  unsubEngine = engine.subscribe((state) => {
    sessionState.value = state
    personalStats.value = persistenceService.getStatsSummary()
    savedSession.value = persistenceService.loadActiveSession()
    if (state?.status === SESSION_STATES.COMPLETED && state.summary) {
      activeView.value = 'result'
    }
  })

  // Auto-restore an unfinished session if the browser refreshed mid-session
  if (savedSession.value) {
    const restored = engine.restoreSavedSession()
    if (restored) {
      lastQuizConfig.value = restored.config
      activeView.value = 'play'
    }
  }
})

onUnmounted(() => {
  unsubEngine?.()
  engine.stopTimer()
})
</script>

<template>
  <div class="aq-root" :class="{ 'aq-fullbleed': fullBleed }">
    <div class="aq-bg-artwork" aria-hidden="true"></div>
    <div class="aq-bg-overlay" aria-hidden="true"></div>

    <div class="aq-layer-fg">
      <header class="aq-header">
        <div class="aq-header-brand">
          <span class="aq-jp-heading">曲当てクイズ</span>
          <span class="aq-en-sub">ANIME MUSIC QUIZ</span>
        </div>

        <div class="aq-header-controls">
          <button
            v-if="activeView !== 'play'"
            class="aq-btn aq-btn-secondary aq-btn-sm"
            :class="{ active: activeView === 'home' }"
            @click="activeView = 'home'"
          >
            ⌂ Setup & Library
          </button>
          <button
            class="aq-btn aq-btn-ghost aq-btn-sm"
            @click="fullBleed = !fullBleed"
          >
            {{ fullBleed ? '⤢ Exit Fullscreen' : '⤢ Fullscreen Mode' }}
          </button>
          <div class="aq-q-badge">{{ headerQuestionLabel }}</div>
          <div class="aq-timer-readout">{{ headerTimerLabel }}</div>
        </div>

        <div class="aq-progress-ribbon">
          <div class="aq-progress-ribbon-fill" :style="{ width: headerProgressPercent + '%' }"></div>
        </div>
      </header>

      <QuizHomeView
        v-if="activeView === 'home'"
        :all-records="records"
        :playable-records="playableRecords"
        :active-video-id="selectedRecord?.id || ''"
        :validate-config="validateSessionConfig"
        :saved-session="savedSession"
        :personal-stats="personalStats"
        :search-library="(q, src) => catalog.searchExistingEndpoint(q, { source: src })"
        :discover-youtube="(song) => catalog.discoverYouTubeCandidates(song)"
        :analyze-song-structure="(song, force) => structureAnalyzer.analyzeSong(song, { force })"
        :get-cached-analysis="(id) => structureAnalyzer.getCachedAnalysis(id)"
        @add-source="handleAddSource"
        @import-batch="handleImportBatch"
        @confirm-youtube="handleConfirmYouTube"
        @update-source="handleUpdateSource"
        @remove-source="handleRemoveSource"
        @verify-demo="handleVerifyDemo"
        @sync-library="handleSyncLibrary"
        @import-json="handleImportJson"
        @export-json="handleExportJson"
        @test-in-stage="handleTestInStage"
        @open-stage="activeView = 'stage'"
        @start-quiz="handleStartQuiz"
        @resume-session="handleResumeSession"
        @discard-session="handleDiscardSession"
        @review-last-session="handleReviewLastSession"
      />

      <QuizGameplayView
        v-else-if="activeView === 'play' && sessionState"
        :session-state="sessionState"
        :personal-stats="personalStats"
        :engine="engine"
        @exit-home="handleExitHome"
        @mark-unavailable="handleMarkUnavailable"
      />

      <QuizResultView
        v-else-if="activeView === 'result' && sessionState?.summary"
        :summary="sessionState.summary"
        @play-again="handlePlayAgain"
        @practice-missed="handlePracticeMissed"
        @back-home="handleExitHome"
      />

      <QuizResultView
        v-else-if="activeView === 'review_past' && reviewSummary"
        :summary="reviewSummary"
        :initial-review-only="true"
        @play-again="activeView = 'home'"
        @practice-missed="handlePracticeMissed"
        @back-home="activeView = 'home'"
      />

      <QuizStagePreview
        v-else
        :playable-records="playableRecords"
        :selected-record="selectedRecord"
        @back-home="activeView = 'home'"
        @mark-unavailable="handleMarkUnavailable"
        @select-record="(r) => selectedRecord = r"
      />
    </div>
  </div>
</template>
