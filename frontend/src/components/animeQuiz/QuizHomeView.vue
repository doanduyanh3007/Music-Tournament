<script setup>
import { ref, computed } from 'vue'
import { inferVideoSourceType } from '../../animeQuiz/VideoPlayerManager.js'
import {
  CHALLENGE_PRESETS,
  DIFFICULTY_LEVELS,
  MEDIA_STATUS,
  MUSICAL_SECTIONS,
  MUSICAL_SECTION_LABELS
} from '../../animeQuiz/types.js'

const props = defineProps({
  allRecords: { type: Array, default: () => [] },
  playableRecords: { type: Array, default: () => [] },
  activeVideoId: { type: String, default: '' },
  validateConfig: { type: Function, required: true },
  savedSession: { type: Object, default: null },
  personalStats: { type: Object, default: null },
  searchLibrary: { type: Function, required: true },
  analyzeSongStructure: { type: Function, required: true },
  getCachedAnalysis: { type: Function, required: true }
})

const emit = defineEmits([
  'add-source',
  'update-source',
  'remove-source',
  'verify-demo',
  'sync-library',
  'import-json',
  'export-json',
  'test-in-stage',
  'open-stage',
  'start-quiz',
  'resume-session',
  'discard-session',
  'review-last-session'
])

// Session Configuration
const lengthMode = ref(20)
const customLength = ref(25)
const answerTimeSeconds = ref(30)
const difficultyPreference = ref('Automatic')
const challengePreset = ref(CHALLENGE_PRESETS.NORMAL)
const allowSongReuse = ref(false)
const sessionWarning = ref(null)

// Library / Search / Manual Add Tabs
const catalogTab = ref('library') // 'library' | 'search' | 'add'
const searchQuery = ref('')
const searchSource = ref('youtube')
const searchResults = ref([])
const searching = ref(false)
const syncing = ref(false)
const syncNotice = ref('')
const formError = ref('')

// Manual / Edit Form
const editingId = ref(null)
const title = ref('')
const animeTitle = ref('')
const artist = ref('')
const category = ref('OP')
const videoUrl = ref('')
const clipStart = ref(0)
const clipDuration = ref(20)
const musicalSection = ref(MUSICAL_SECTIONS.CHORUS)
const enableMultiSegment = ref(false)
const seg2Start = ref(60)
const seg2Duration = ref(10)
const seg2Label = ref(MUSICAL_SECTIONS.CHORUS)
const familiarity = ref('')
const lyricsHint = ref('')

// Structure Analysis Inspector
const inspectingSong = ref(null)
const analysisResult = ref(null)
const analyzing = ref(false)

const requestedCount = computed(() => {
  if (lengthMode.value === 'custom') {
    return Math.max(1, Math.min(500, Math.floor(Number(customLength.value) || 1)))
  }
  return lengthMode.value
})

const capacityCheck = computed(() =>
  props.validateConfig({
    questionCount: requestedCount.value,
    difficultyPreference: difficultyPreference.value,
    allowSongReuse: allowSongReuse.value
  })
)

const mediaSummaryCounts = computed(() => {
  let playable = 0
  let previewOnly = 0
  let needsConfig = 0
  for (const r of props.allRecords) {
    if (r.mediaStatus === MEDIA_STATUS.AUDIO_PREVIEW_ONLY) previewOnly += 1
    else if (r.mediaStatus === MEDIA_STATUS.NEEDS_MEDIA_CONFIG || r.mediaStatus === MEDIA_STATUS.UNAVAILABLE) needsConfig += 1
    else if (r.videoUrl) playable += 1
  }
  return { playable, previewOnly, needsConfig }
})

const lastSessionWithMissed = computed(() =>
  (props.personalStats?.recentSessions || []).find((s) => (s.incorrectQuestions?.length || 0) > 0) || null
)

function handleStartQuiz(overrideCount = null, forceReuse = null) {
  sessionWarning.value = null
  const nextCount = overrideCount ?? requestedCount.value
  const nextReuse = forceReuse !== null ? forceReuse : allowSongReuse.value

  const check = props.validateConfig({
    questionCount: nextCount,
    difficultyPreference: difficultyPreference.value,
    allowSongReuse: nextReuse
  })

  if (!check.ok) {
    sessionWarning.value = check
    return
  }

  emit('start-quiz', {
    questionCount: nextCount,
    answerTimeSeconds: answerTimeSeconds.value,
    difficultyPreference: difficultyPreference.value,
    challengePreset: challengePreset.value,
    allowSongReuse: nextReuse
  })
}

function resetForm() {
  editingId.value = null
  title.value = ''
  animeTitle.value = ''
  artist.value = ''
  category.value = 'OP'
  videoUrl.value = ''
  clipStart.value = 0
  clipDuration.value = 20
  musicalSection.value = MUSICAL_SECTIONS.CHORUS
  enableMultiSegment.value = false
  seg2Start.value = 60
  seg2Duration.value = 10
  seg2Label.value = MUSICAL_SECTIONS.CHORUS
  familiarity.value = ''
  lyricsHint.value = ''
  formError.value = ''
}

function startEditRecord(item) {
  editingId.value = item.id
  title.value = item.title
  animeTitle.value = item.animeTitle
  artist.value = item.artist
  category.value = item.category || 'OP'
  videoUrl.value = item.videoUrl
  const segs = Array.isArray(item.segments) && item.segments.length > 0
    ? item.segments
    : [{ start: item.clipStart || 0, duration: item.clipDuration || 20, label: item.musicalSection || MUSICAL_SECTIONS.CHORUS }]
  clipStart.value = segs[0].start
  clipDuration.value = segs[0].duration
  musicalSection.value = segs[0].label || MUSICAL_SECTIONS.CHORUS
  if (segs.length > 1) {
    enableMultiSegment.value = true
    seg2Start.value = segs[1].start
    seg2Duration.value = segs[1].duration
    seg2Label.value = segs[1].label || MUSICAL_SECTIONS.CHORUS
  } else {
    enableMultiSegment.value = false
  }
  familiarity.value = item.familiarity ?? ''
  lyricsHint.value = item.lyricsHint || ''
  formError.value = ''
  catalogTab.value = 'add'
}

function submitSource() {
  formError.value = ''
  const segments = [
    { start: Math.max(0, Number(clipStart.value) || 0), duration: Math.max(2, Number(clipDuration.value) || 20), label: musicalSection.value }
  ]
  if (enableMultiSegment.value) {
    segments.push({
      start: Math.max(0, Number(seg2Start.value) || 0),
      duration: Math.max(2, Number(seg2Duration.value) || 10),
      label: seg2Label.value
    })
  }

  const payload = {
    title: title.value,
    animeTitle: animeTitle.value,
    artist: artist.value,
    category: category.value,
    videoUrl: videoUrl.value,
    videoSourceType: inferVideoSourceType(videoUrl.value),
    clipStart: segments[0].start,
    clipDuration: segments[0].duration,
    musicalSection: segments[0].label,
    segments,
    familiarity: familiarity.value === '' ? null : Number(familiarity.value),
    lyricsHint: lyricsHint.value
  }

  try {
    if (editingId.value) {
      emit('update-source', editingId.value, payload)
    } else {
      emit('add-source', payload)
    }
    resetForm()
    catalogTab.value = 'library'
  } catch (err) {
    formError.value = err?.message || 'Unable to save video source.'
  }
}

async function handleSyncLibrary() {
  syncing.value = true
  syncNotice.value = ''
  formError.value = ''
  emit('sync-library', (result, err) => {
    syncing.value = false
    if (err) {
      formError.value = err
    } else {
      syncNotice.value = `Synced ${result.imported} new song(s) (${result.skippedDuplicates} already present, ${result.previewOnlyCount} preview-only, ${result.needsConfigCount} need video URL).`
    }
  })
}

async function executeSearch() {
  if (!searchQuery.value.trim()) return
  searching.value = true
  formError.value = ''
  try {
    searchResults.value = await props.searchLibrary(searchQuery.value, searchSource.value)
  } catch (err) {
    formError.value = err?.message || 'Search endpoint unavailable (requires backend running).'
  } finally {
    searching.value = false
  }
}

function addSearchResult(res) {
  formError.value = ''
  try {
    emit('add-source', {
      title: res.title,
      animeTitle: res.animeTitle || 'YouTube Search',
      artist: res.artist,
      videoUrl: res.videoUrl,
      audioPreviewUrl: res.audioPreviewUrl,
      artworkUrl: res.artworkUrl,
      recordOrigin: 'search',
      sourceAttribution: 'Added via /api/search'
    })
    syncNotice.value = `Added "${res.title}" to Anime Music Quiz.`
  } catch (err) {
    formError.value = err?.message || 'Could not add song.'
  }
}

async function inspectStructure(item) {
  inspectingSong.value = item
  analyzing.value = true
  try {
    analysisResult.value = await props.analyzeSongStructure(item, false)
  } finally {
    analyzing.value = false
  }
}

function applyCandidateSegment(cand) {
  if (!inspectingSong.value || !cand) return
  emit('update-source', inspectingSong.value.id, {
    clipStart: cand.clipStart,
    clipDuration: cand.clipDuration,
    musicalSection: cand.section,
    segments: [{ start: cand.clipStart, duration: cand.clipDuration, label: cand.section }]
  })
  syncNotice.value = `Applied ${cand.label} to "${inspectingSong.value.title}".`
  inspectingSong.value = null
}

function handleJsonFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    try {
      emit('import-json', String(reader.result || '[]'))
    } catch {
      formError.value = 'Invalid JSON file.'
    }
  }
  reader.readAsText(file)
  event.target.value = ''
}

function statusLabel(item) {
  if (item.mediaStatus === MEDIA_STATUS.AUDIO_PREVIEW_ONLY) return 'audio preview only (no YouTube video)'
  if (item.mediaStatus === MEDIA_STATUS.NEEDS_MEDIA_CONFIG) return 'needs video URL'
  if (item.availabilityStatus === 'unavailable') return 'unavailable'
  if (item.recordOrigin === 'demo' && !item.mediaVerified) return 'unverified demo'
  return item.videoSourceType ? `${item.videoSourceType} ready` : 'ready'
}
</script>

<template>
  <div class="aq-home-outer">
    <!-- Resume Unfinished Session Banner -->
    <section v-if="savedSession" class="aq-panel aq-resume-banner">
      <div>
        <span class="aq-tag aq-tag-demo">SAVED SESSION</span>
        <b style="margin-left: 8px;">Unfinished Quiz Found</b>
        <p class="aq-muted" style="margin-top: 3px;">
          Question {{ (savedSession.currentIndex || 0) + 1 }} / {{ savedSession.questions?.length || 0 }}
          · Quiz Score: <b>{{ (savedSession.quizScore || 0).toLocaleString() }}</b>
          · Challenge Bonus: <b>+{{ (savedSession.challengeBonus || 0).toLocaleString() }}</b>
        </p>
      </div>
      <div style="display: flex; gap: 8px;">
        <button type="button" class="aq-btn aq-btn-primary aq-btn-sm" @click="$emit('resume-session')">▶ Resume</button>
        <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="$emit('discard-session')">Discard</button>
      </div>
    </section>

    <div class="aq-home-wrap">
      <!-- Left Column: Session Setup + Library / Search / Add -->
      <div class="aq-home-col-stack">
        <section class="aq-panel">
          <div style="display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; flex-wrap: wrap;">
            <div>
              <p class="aq-eyebrow">SINGLE-PLAYER ANIME MUSIC QUIZ</p>
              <h2 class="aq-title-lg">Configure Quiz Match</h2>
            </div>
            <span class="aq-tag aq-tag-user">{{ playableRecords.length }} Video-Playable</span>
          </div>

          <div class="aq-config-block">
            <label class="aq-panel-label">Session Length (Questions)</label>
            <div class="aq-pill-row">
              <button
                v-for="preset in [20, 50, 100]"
                :key="preset"
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :class="{ active: lengthMode === preset }"
                @click="lengthMode = preset; sessionWarning = null"
              >
                {{ preset }} Songs
              </button>
              <button
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :class="{ active: lengthMode === 'custom' }"
                @click="lengthMode = 'custom'; sessionWarning = null"
              >
                Custom
              </button>
              <input
                v-if="lengthMode === 'custom'"
                v-model.number="customLength"
                type="number"
                min="1"
                max="500"
                class="aq-input aq-input-inline"
                aria-label="Custom question count"
              />
            </div>
          </div>

          <div class="aq-form-row" style="margin-top: 12px;">
            <div class="aq-config-block" style="margin-top: 0;">
              <label class="aq-panel-label">Timer Duration</label>
              <div class="aq-pill-row">
                <button
                  v-for="sec in [15, 20, 30, 45]"
                  :key="sec"
                  type="button"
                  class="aq-btn aq-btn-secondary aq-btn-sm"
                  :class="{ active: answerTimeSeconds === sec }"
                  @click="answerTimeSeconds = sec"
                >
                  {{ sec }}s
                </button>
              </div>
            </div>

            <div class="aq-config-block" style="margin-top: 0;">
              <label class="aq-panel-label">Special Challenges (Speed / Short Memory)</label>
              <div class="aq-pill-row">
                <button
                  v-for="p in [
                    { id: CHALLENGE_PRESETS.OFF, label: 'Off' },
                    { id: CHALLENGE_PRESETS.LIGHT, label: 'Light' },
                    { id: CHALLENGE_PRESETS.NORMAL, label: 'Normal' },
                    { id: CHALLENGE_PRESETS.CHAOS, label: 'Chaos' }
                  ]"
                  :key="p.id"
                  type="button"
                  class="aq-btn aq-btn-secondary aq-btn-sm"
                  :class="{ active: challengePreset === p.id }"
                  @click="challengePreset = p.id"
                >
                  {{ p.label }}
                </button>
              </div>
            </div>
          </div>

          <div class="aq-config-block">
            <label class="aq-panel-label">Difficulty Preference</label>
            <div class="aq-pill-row">
              <button
                v-for="d in ['Automatic', DIFFICULTY_LEVELS.EASY, DIFFICULTY_LEVELS.NORMAL, DIFFICULTY_LEVELS.HARD]"
                :key="d"
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :class="{ active: difficultyPreference === d }"
                @click="difficultyPreference = d; sessionWarning = null"
              >
                {{ d }}
              </button>
            </div>
          </div>

          <label class="aq-checkbox-row" style="margin-top: 12px;">
            <input v-model="allowSongReuse" type="checkbox" />
            <span>Reuse songs with varied clips/analyzed sections when requested length exceeds library size</span>
          </label>

          <div v-if="!capacityCheck.ok || sessionWarning" class="aq-warning-box" style="margin-top: 12px;">
            <strong>Cannot Start {{ requestedCount }}-Question Session</strong>
            <p class="aq-muted" style="margin-top: 4px;">{{ (sessionWarning || capacityCheck).reason }}</p>
            <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 10px;">
              <button
                v-if="(sessionWarning || capacityCheck).suggestedCount >= 4"
                type="button"
                class="aq-btn aq-btn-primary aq-btn-sm"
                @click="handleStartQuiz((sessionWarning || capacityCheck).suggestedCount, false)"
              >
                ▶ Start Valid {{ (sessionWarning || capacityCheck).suggestedCount }}-Song Session
              </button>
              <button
                v-if="(sessionWarning || capacityCheck).canUseReuse && !allowSongReuse"
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                @click="allowSongReuse = true; handleStartQuiz(requestedCount, true)"
              >
                ↻ Enable Clip Reuse & Start {{ requestedCount }}
              </button>
            </div>
          </div>

          <div style="display: flex; gap: 10px; flex-wrap: wrap; margin-top: 14px;">
            <button
              type="button"
              class="aq-btn aq-btn-primary"
              :disabled="!capacityCheck.ok"
              @click="handleStartQuiz()"
            >
              ▶ Start {{ requestedCount }}-Song Quiz
            </button>
            <button type="button" class="aq-btn aq-btn-secondary" @click="$emit('open-stage')">
              🎬 Video Stage Preview
            </button>
          </div>
        </section>

        <!-- Unified Song Collection, Existing Library Sync & Search -->
        <section class="aq-panel">
          <div style="display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap;">
            <div class="aq-pill-row">
              <button
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :class="{ active: catalogTab === 'library' }"
                @click="catalogTab = 'library'"
              >
                🎵 Collection ({{ allRecords.length }})
              </button>
              <button
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :class="{ active: catalogTab === 'search' }"
                @click="catalogTab = 'search'"
              >
                🔍 Search & Add
              </button>
              <button
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :class="{ active: catalogTab === 'add' }"
                @click="resetForm(); catalogTab = 'add'"
              >
                + {{ editingId ? 'Edit Song' : 'Manual Entry' }}
              </button>
            </div>

            <div style="display: flex; gap: 6px; flex-wrap: wrap;">
              <button
                type="button"
                class="aq-btn aq-btn-secondary aq-btn-sm"
                :disabled="syncing"
                @click="handleSyncLibrary"
              >
                {{ syncing ? 'Syncing...' : '⇩ Sync Existing Library' }}
              </button>
              <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="$emit('export-json')">Export</button>
              <label class="aq-btn aq-btn-ghost aq-btn-sm" style="cursor: pointer;">
                Import
                <input type="file" accept="application/json" style="display: none;" @change="handleJsonFile" />
              </label>
            </div>
          </div>

          <p v-if="syncNotice" class="aq-notice-text" style="margin-top: 8px;">{{ syncNotice }}</p>
          <p v-if="formError" class="aq-error-text" style="margin-top: 8px;">{{ formError }}</p>

          <!-- TAB 1: COLLECTION LIST -->
          <div v-if="catalogTab === 'library'" style="margin-top: 12px;">
            <p class="aq-muted" style="font-size: 12px; margin-bottom: 8px;">
              Playable Video: <b>{{ mediaSummaryCounts.playable }}</b> ·
              Preview-Only (needs YouTube URL): <b>{{ mediaSummaryCounts.previewOnly }}</b> ·
              Needs Config/Unavailable: <b>{{ mediaSummaryCounts.needsConfig }}</b>
            </p>

            <div v-if="allRecords.length === 0" class="aq-empty-state">
              <h3>No Anime Quiz Songs Yet</h3>
              <p class="aq-muted">
                Click <b>Sync Existing Library</b> to pull songs from your Music-Tournament library/tournaments,
                use <b>Search & Add</b>, or enter YouTube/MP4 URLs manually.
              </p>
            </div>

            <div v-else class="aq-source-list">
              <div v-for="item in allRecords" :key="item.id" class="aq-source-item">
                <div style="min-width: 0; flex: 1;">
                  <div style="display: flex; align-items: center; gap: 6px; flex-wrap: wrap;">
                    <b>{{ item.title }}</b>
                    <span class="aq-tag aq-tag-user">{{ item.recordOrigin }}</span>
                    <span
                      class="aq-tag"
                      :class="(item.mediaStatus === 'verified_youtube' || item.mediaStatus === 'verified_mp4') ? 'aq-tag-ok' : 'aq-tag-err'"
                    >
                      {{ statusLabel(item) }}
                    </span>
                    <span v-if="item.segments?.length > 1" class="aq-tag aq-tag-demo">
                      {{ item.segments.length }}-Segment
                    </span>
                  </div>
                  <p class="aq-muted" style="font-size: 12px; margin-top: 2px;">
                    {{ item.animeTitle || 'Anime TBA' }} · {{ item.artist || 'Artist TBA' }} ·
                    Clip: {{ item.clipStart }}s ({{ item.clipDuration }}s)
                    <template v-if="getCachedAnalysis(item.id)?.isGenuineAudioAnalysis"> · Analyzed</template>
                  </p>
                </div>

                <div style="display: flex; gap: 5px; flex-shrink: 0; flex-wrap: wrap;">
                  <button
                    type="button"
                    class="aq-btn aq-btn-secondary aq-btn-sm"
                    @click="inspectStructure(item)"
                  >
                    🔬 Analyze
                  </button>
                  <button
                    type="button"
                    class="aq-btn aq-btn-secondary aq-btn-sm"
                    @click="startEditRecord(item)"
                  >
                    Edit
                  </button>
                  <button
                    v-if="item.videoUrl"
                    type="button"
                    class="aq-btn aq-btn-secondary aq-btn-sm"
                    :class="{ active: activeVideoId === item.id }"
                    @click="$emit('test-in-stage', item)"
                  >
                    ▶
                  </button>
                  <button
                    type="button"
                    class="aq-btn aq-btn-ghost aq-btn-sm"
                    @click="$emit('remove-source', item.id)"
                  >
                    ✕
                  </button>
                </div>
              </div>
            </div>
          </div>

          <!-- TAB 2: SEARCH EXISTING / YOUTUBE ENDPOINT -->
          <div v-else-if="catalogTab === 'search'" style="margin-top: 12px;">
            <div style="display: flex; gap: 8px; flex-wrap: wrap;">
              <input
                v-model="searchQuery"
                class="aq-input"
                style="flex: 1; min-width: 180px;"
                placeholder="Search anime OP/ED or paste YouTube URL..."
                @keydown.enter="executeSearch"
              />
              <select v-model="searchSource" class="aq-input" style="width: 130px;">
                <option value="youtube">YouTube</option>
                <option value="all">All Sources</option>
              </select>
              <button type="button" class="aq-btn aq-btn-primary aq-btn-sm" :disabled="searching" @click="executeSearch">
                {{ searching ? '...' : 'Search' }}
              </button>
            </div>

            <div v-if="searchResults.length > 0" class="aq-source-list" style="margin-top: 10px;">
              <div v-for="(res, idx) in searchResults" :key="idx" class="aq-source-item">
                <div style="min-width: 0; flex: 1;">
                  <b>{{ res.title }}</b>
                  <p class="aq-muted" style="font-size: 12px;">
                    {{ res.artist || 'Unknown' }} ·
                    <span :style="{ color: res.hasYouTubeVideo ? '#86efac' : '#fda4af' }">
                      {{ res.hasYouTubeVideo ? 'YouTube Video Available' : 'Audio Preview Only (Needs YouTube URL)' }}
                    </span>
                  </p>
                </div>
                <button type="button" class="aq-btn aq-btn-primary aq-btn-sm" @click="addSearchResult(res)">
                  + Add
                </button>
              </div>
            </div>
          </div>

          <!-- TAB 3: MANUAL ADD / EDIT FORM (INCLUDING MULTI-SEGMENT) -->
          <div v-else class="aq-form-stack">
            <label class="aq-field">
              Song Title *
              <input v-model="title" class="aq-input" placeholder="Song title" />
            </label>
            <div class="aq-form-row">
              <label class="aq-field">
                Anime Title
                <input v-model="animeTitle" class="aq-input" placeholder="Anime series" />
              </label>
              <label class="aq-field">
                Artist / Band
                <input v-model="artist" class="aq-input" placeholder="Artist name" />
              </label>
            </div>
            <label class="aq-field">
              YouTube or Direct MP4/WebM URL *
              <input v-model="videoUrl" class="aq-input" placeholder="https://www.youtube.com/watch?v=... or .mp4" />
            </label>
            <div class="aq-form-row">
              <label class="aq-field">
                Segment 1 Start (sec)
                <input v-model.number="clipStart" type="number" min="0" class="aq-input" />
              </label>
              <label class="aq-field">
                Segment 1 Duration (sec)
                <input v-model.number="clipDuration" type="number" min="2" max="60" class="aq-input" />
              </label>
            </div>
            <div class="aq-form-row">
              <label class="aq-field">
                Segment 1 Section
                <select v-model="musicalSection" class="aq-input">
                  <option v-for="(label, key) in MUSICAL_SECTION_LABELS" :key="key" :value="key">{{ label }}</option>
                </select>
              </label>
              <label class="aq-field">
                Familiarity (0–100, optional)
                <input v-model="familiarity" type="number" min="0" max="100" class="aq-input" placeholder="Est. 50" />
              </label>
            </div>

            <label class="aq-checkbox-row">
              <input v-model="enableMultiSegment" type="checkbox" />
              <span>Enable Multi-Segment Sequential Playback (e.g. Intro then Chorus)</span>
            </label>

            <div v-if="enableMultiSegment" class="aq-form-row">
              <label class="aq-field">
                Segment 2 Start (sec)
                <input v-model.number="seg2Start" type="number" min="0" class="aq-input" />
              </label>
              <label class="aq-field">
                Segment 2 Duration (sec)
                <input v-model.number="seg2Duration" type="number" min="2" max="60" class="aq-input" />
              </label>
            </div>

            <label class="aq-field">
              Prepared Lyrics Clue (optional)
              <input v-model="lyricsHint" class="aq-input" placeholder="Prepared clue only" />
            </label>

            <div style="display: flex; gap: 8px;">
              <button type="button" class="aq-btn aq-btn-primary" @click="submitSource">
                {{ editingId ? 'Save Changes' : '+ Add Song' }}
              </button>
              <button v-if="editingId" type="button" class="aq-btn aq-btn-ghost" @click="resetForm(); catalogTab = 'library'">
                Cancel
              </button>
            </div>
          </div>
        </section>
      </div>

      <!-- Right Column: Persistent Personal Best, Stats & Structure Analyzer -->
      <aside class="aq-home-col-stack">
        <section class="aq-panel">
          <p class="aq-eyebrow">PERSISTENT PROFILE</p>
          <h3 style="margin: 0 0 6px;">Personal Best & Stats</h3>
          <div class="aq-score-num">{{ (personalStats?.personalBest?.highestSessionScore || 0).toLocaleString() }}</div>
          <p class="aq-muted">Highest Total Score (Quiz + Challenge)</p>

          <div class="aq-stat-list">
            <div class="aq-stat-row"><span>Highest Accuracy</span><b>{{ personalStats?.personalBest?.highestAccuracy || 0 }}%</b></div>
            <div class="aq-stat-row"><span>Best Streak</span><b>{{ personalStats?.personalBest?.bestStreak || 0 }}</b></div>
            <div class="aq-stat-row"><span>Lifetime Accuracy</span><b>{{ personalStats?.lifetime?.accuracy || 0 }}%</b></div>
            <div class="aq-stat-row"><span>Total Correct</span><b>{{ personalStats?.lifetime?.totalCorrect || 0 }}</b></div>
            <div class="aq-stat-row"><span>Avg Response</span><b>{{ personalStats?.lifetime?.averageResponseTime || 0 }}s</b></div>
            <div class="aq-stat-row"><span>Challenge Pass Rate</span><b>{{ personalStats?.lifetime?.challengeCompletionRate || 0 }}%</b></div>
          </div>

          <button
            v-if="lastSessionWithMissed"
            type="button"
            class="aq-btn aq-btn-secondary aq-btn-sm"
            style="width: 100%; margin-top: 12px;"
            @click="$emit('review-last-session', lastSessionWithMissed)"
          >
            🎧 Review Last Missed Songs ({{ lastSessionWithMissed.incorrectQuestions.length }})
          </button>
        </section>

        <!-- Music Structure Analysis Inspector -->
        <section v-if="inspectingSong" class="aq-panel">
          <div style="display: flex; justify-content: space-between; align-items: center;">
            <div>
              <p class="aq-eyebrow">MUSIC STRUCTURE & SUITABILITY</p>
              <h3 style="margin: 0; font-size: 16px;">{{ inspectingSong.title }}</h3>
            </div>
            <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="inspectingSong = null">✕</button>
          </div>

          <p v-if="analyzing" class="aq-muted" style="margin-top: 10px;">Analyzing accessible audio structure...</p>

          <div v-else-if="analysisResult" style="margin-top: 10px;">
            <span class="aq-tag" :class="analysisResult.isGenuineAudioAnalysis ? 'aq-tag-ok' : 'aq-tag-demo'">
              {{ analysisResult.isGenuineAudioAnalysis ? analysisResult.analysisMode : 'Estimated / Manual Fallback' }}
            </span>
            <p class="aq-muted" style="margin-top: 6px; font-size: 12px;">{{ analysisResult.note }}</p>

            <div class="aq-source-list" style="margin-top: 10px; max-height: 220px;">
              <div v-for="(cand, i) in analysisResult.candidates" :key="i" class="aq-source-item">
                <div>
                  <b>{{ cand.label }}</b>
                  <p class="aq-muted" style="font-size: 11px;">
                    Suitability: <b>{{ cand.suitabilityScore }}/100</b> · {{ cand.reason }}
                  </p>
                </div>
                <button type="button" class="aq-btn aq-btn-primary aq-btn-sm" @click="applyCandidateSegment(cand)">
                  Use
                </button>
              </div>
            </div>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>
