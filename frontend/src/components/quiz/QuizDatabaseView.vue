<script setup>
import { ref, computed, nextTick, onUnmounted } from 'vue'
import { MUSICAL_SECTIONS, MUSICAL_SECTION_LABELS } from '../../quiz/types.js'
import { inferVideoSourceType } from '../../quiz/songDatabase.js'
import { VideoPlayerManager } from '../../quiz/VideoPlayerManager.js'

const props = defineProps({
  songs: { type: Array, default: () => [] }
})

const emit = defineEmits(['add-song', 'update-song', 'remove-song', 'import-songs', 'reset-songs', 'back'])

const search = ref('')
const filterCategory = ref('ALL')
const editingSong = ref(null)
const showForm = ref(false)
const formError = ref('')
const previewSongId = ref(null)
const previewYtRef = ref(null)
const previewMp4Ref = ref(null)
const playerManager = new VideoPlayerManager()

const form = ref(createEmptyForm())

function createEmptyForm() {
  return {
    title: '',
    animeTitle: '',
    artist: '',
    category: 'OP',
    videoUrl: '',
    videoSourceType: 'youtube',
    clipStart: 40,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 75,
    recognizability: 75,
    popularity: 75,
    lyricsHint: '',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  }
}

const filteredSongs = computed(() => {
  const q = search.value.trim().toLowerCase()
  return props.songs.filter((s) => {
    if (filterCategory.value !== 'ALL' && s.category !== filterCategory.value) return false
    if (!q) return true
    return (
      s.title.toLowerCase().includes(q) ||
      s.animeTitle.toLowerCase().includes(q) ||
      s.artist.toLowerCase().includes(q)
    )
  })
})

function openAdd() {
  editingSong.value = null
  form.value = createEmptyForm()
  formError.value = ''
  showForm.value = true
}

function openEdit(song) {
  editingSong.value = song
  form.value = {
    title: song.title,
    animeTitle: song.animeTitle,
    artist: song.artist,
    category: song.category,
    videoUrl: song.videoUrl,
    videoSourceType: song.videoSourceType || inferVideoSourceType(song.videoUrl),
    clipStart: song.clipStart,
    clipDuration: song.clipDuration,
    musicalSection: song.musicalSection,
    familiarity: song.familiarity,
    recognizability: song.recognizability,
    popularity: song.popularity,
    lyricsHint: song.lyricsHint,
    instrumentalUrl: song.instrumentalUrl || '',
    availabilityStatus: song.availabilityStatus || 'available'
  }
  formError.value = ''
  showForm.value = true
}

function saveForm() {
  if (!form.value.title.trim()) {
    formError.value = 'Song title is required.'
    return
  }
  if (!form.value.videoUrl.trim()) {
    formError.value = 'Video URL (YouTube or MP4) is required.'
    return
  }
  const payload = {
    ...form.value,
    videoSourceType: form.value.videoSourceType || inferVideoSourceType(form.value.videoUrl)
  }
  if (editingSong.value) {
    emit('update-song', editingSong.value.id, payload)
  } else {
    emit('add-song', payload)
  }
  showForm.value = false
}

async function togglePreview(song) {
  if (previewSongId.value === song.id) {
    playerManager.cleanup()
    previewSongId.value = null
    return
  }
  previewSongId.value = song.id
  await nextTick()
  await playerManager.loadAndPlay({
    containerEl: previewYtRef.value,
    videoEl: previewMp4Ref.value,
    url: song.videoUrl,
    sourceType: song.videoSourceType || 'youtube',
    clipStart: song.clipStart || 0,
    clipDuration: song.clipDuration || 20
  })
}

function exportJson() {
  const blob = new Blob([JSON.stringify(props.songs, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'anime-music-quiz-songs.json'
  a.click()
  URL.revokeObjectURL(url)
}

function handleImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    try {
      const data = JSON.parse(String(reader.result || '[]'))
      emit('import-songs', data)
    } catch {
      formError.value = 'Invalid JSON file.'
    }
  }
  reader.readAsText(file)
  event.target.value = ''
}

onUnmounted(() => {
  playerManager.cleanup()
})
</script>

<template>
  <div class="aq-db-shell">
    <div class="aq-card">
      <div class="aq-card-header">
        <div>
          <p class="aq-eyebrow">MODULAR SONG CATALOG</p>
          <h2 class="aq-title-xl">Anime Song Database ({{ songs.length }})</h2>
        </div>
        <div class="aq-header-actions">
          <button class="aq-btn aq-btn-primary" @click="openAdd">+ Add Song</button>
          <button class="aq-btn aq-btn-secondary" @click="exportJson">Export JSON</button>
          <label class="aq-btn aq-btn-secondary" style="cursor: pointer;">
            Import JSON
            <input type="file" accept="application/json" style="display: none;" @change="handleImportFile" />
          </label>
          <button class="aq-btn aq-btn-ghost" @click="$emit('reset-songs')">Reset Defaults</button>
          <button class="aq-btn aq-btn-ghost" @click="$emit('back')">← Main Menu</button>
        </div>
      </div>

      <div class="aq-db-filters">
        <input
          v-model="search"
          type="text"
          class="aq-input"
          placeholder="Search song title, anime, or artist..."
        />
        <div class="aq-pill-row">
          <button
            v-for="cat in ['ALL', 'OP', 'ED', 'Insert Song', 'Character Song']"
            :key="cat"
            class="aq-select-pill"
            :class="{ active: filterCategory === cat }"
            @click="filterCategory = cat"
          >
            {{ cat }}
          </button>
        </div>
      </div>

      <!-- Clip Test Stage -->
      <div v-if="previewSongId" class="aq-replay-stage">
        <div class="aq-video-frame aq-video-frame-sm">
          <div ref="previewYtRef" class="aq-media-layer"></div>
          <video ref="previewMp4Ref" class="aq-media-layer" playsinline controls></video>
        </div>
      </div>

      <div class="aq-db-list">
        <div v-for="song in filteredSongs" :key="song.id" class="aq-db-row">
          <div class="aq-db-info">
            <div class="aq-db-title-row">
              <strong>{{ song.title }}</strong>
              <span class="aq-badge aq-badge-muted">{{ song.category }}</span>
              <span class="aq-diff-badge" :class="'diff-' + (song.songDifficultyLevel || 'Normal').toLowerCase()">
                Song Diff: {{ song.songDifficultyLevel }} ({{ song.songDifficulty }})
              </span>
              <span v-if="song.availabilityStatus === 'unavailable'" class="aq-badge aq-badge-pink">Unavailable</span>
            </div>
            <p class="aq-muted">
              {{ song.animeTitle }} · {{ song.artist }} · {{ song.videoSourceType.toUpperCase() }}
              · Clip: {{ song.clipStart }}s ({{ song.clipDuration }}s · {{ MUSICAL_SECTION_LABELS[song.musicalSection] || song.musicalSection }})
            </p>
          </div>

          <div class="aq-db-actions">
            <button class="aq-btn aq-btn-secondary aq-btn-xs" @click="togglePreview(song)">
              {{ previewSongId === song.id ? '⏹ Stop' : '▶ Test' }}
            </button>
            <button class="aq-btn aq-btn-secondary aq-btn-xs" @click="openEdit(song)">Edit</button>
            <button class="aq-btn aq-btn-ghost aq-btn-xs" @click="$emit('remove-song', song.id)">Delete</button>
          </div>
        </div>
      </div>
    </div>

    <!-- Add / Edit Song Modal -->
    <div v-if="showForm" class="aq-fullscreen-modal">
      <div class="aq-card aq-form-modal">
        <div class="aq-card-header">
          <h3>{{ editingSong ? 'Edit Song' : 'Add New Anime Song' }}</h3>
          <button class="aq-btn aq-btn-ghost aq-btn-xs" @click="showForm = false">✕</button>
        </div>

        <p v-if="formError" class="aq-form-error">{{ formError }}</p>

        <div class="aq-form-grid">
          <label>
            Song Title *
            <input v-model="form.title" class="aq-input" placeholder="e.g. Seishun Complex" />
          </label>
          <label>
            Anime Title *
            <input v-model="form.animeTitle" class="aq-input" placeholder="e.g. Bocchi the Rock!" />
          </label>
          <label>
            Artist / Band
            <input v-model="form.artist" class="aq-input" placeholder="e.g. Kessoku Band" />
          </label>
          <label>
            Category
            <select v-model="form.category" class="aq-input">
              <option value="OP">OP (Opening)</option>
              <option value="ED">ED (Ending)</option>
              <option value="Insert Song">Insert Song</option>
              <option value="Character Song">Character Song</option>
            </select>
          </label>
          <label class="aq-span-2">
            Video URL (YouTube or Direct MP4) *
            <input
              v-model="form.videoUrl"
              class="aq-input"
              placeholder="https://www.youtube.com/watch?v=... or https://.../clip.mp4"
              @input="form.videoSourceType = inferVideoSourceType(form.videoUrl)"
            />
          </label>
          <label>
            Source Type
            <select v-model="form.videoSourceType" class="aq-input">
              <option value="youtube">YouTube Embed</option>
              <option value="mp4">Direct MP4 / WebM</option>
            </select>
          </label>
          <label>
            Musical Section
            <select v-model="form.musicalSection" class="aq-input">
              <option v-for="(label, key) in MUSICAL_SECTION_LABELS" :key="key" :value="key">{{ label }}</option>
            </select>
          </label>
          <label>
            Clip Start (seconds)
            <input v-model.number="form.clipStart" type="number" min="0" class="aq-input" />
          </label>
          <label>
            Clip Duration (seconds)
            <input v-model.number="form.clipDuration" type="number" min="3" max="60" class="aq-input" />
          </label>
          <label>
            Estimated Familiarity (0–100)
            <input v-model.number="form.familiarity" type="number" min="0" max="100" class="aq-input" />
          </label>
          <label>
            Recognizability (0–100)
            <input v-model.number="form.recognizability" type="number" min="0" max="100" class="aq-input" />
          </label>
          <label class="aq-span-2">
            Lyrics Hint / Clue
            <input v-model="form.lyricsHint" class="aq-input" placeholder="Short permitted clue or English lyric summary" />
          </label>
          <label class="aq-span-2">
            Optional Instrumental Clip URL (for Instrument Only Challenge)
            <input v-model="form.instrumentalUrl" class="aq-input" placeholder="https://.../instrumental.mp4" />
          </label>
        </div>

        <div class="aq-form-actions">
          <button class="aq-btn aq-btn-ghost" @click="showForm = false">Cancel</button>
          <button class="aq-btn aq-btn-primary" @click="saveForm">Save Song</button>
        </div>
      </div>
    </div>
  </div>
</template>
