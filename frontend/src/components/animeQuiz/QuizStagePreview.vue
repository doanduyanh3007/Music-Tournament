<script setup>
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from 'vue'
import { VideoPlayerManager } from '../../animeQuiz/VideoPlayerManager.js'
import { PLAYER_STATES } from '../../animeQuiz/types.js'

const props = defineProps({
  playableRecords: { type: Array, default: () => [] },
  selectedRecord: { type: Object, default: null }
})

const emit = defineEmits(['back-home', 'mark-unavailable', 'select-record'])

const playerManager = new VideoPlayerManager()
const playerState = ref(playerManager.getState())
const ytHostRef = ref(null)
const mp4VideoRef = ref(null)
const currentIndex = ref(0)
const preloadedMeta = ref(null)

let unsub = null

const activeItem = computed(() => {
  if (props.selectedRecord) return props.selectedRecord
  return props.playableRecords[currentIndex.value] || null
})

const nextItem = computed(() => {
  if (props.playableRecords.length <= 1) return null
  const idx = props.playableRecords.findIndex((r) => r.id === activeItem.value?.id)
  const nextIdx = idx >= 0 ? (idx + 1) % props.playableRecords.length : 0
  return props.playableRecords[nextIdx] || null
})

async function loadActiveClip() {
  if (!activeItem.value) {
    playerManager.cleanup()
    preloadedMeta.value = null
    return
  }

  await nextTick()
  preloadedMeta.value = playerManager.preloadNextMetadata(nextItem.value)

  await playerManager.loadAndPlay({
    containerEl: ytHostRef.value,
    videoEl: mp4VideoRef.value,
    url: activeItem.value.videoUrl,
    sourceType: activeItem.value.videoSourceType,
    clipStart: activeItem.value.clipStart,
    clipDuration: activeItem.value.clipDuration,
    availabilityStatus: activeItem.value.availabilityStatus
  })

  if (
    playerState.value.status === PLAYER_STATES.UNAVAILABLE ||
    playerState.value.status === PLAYER_STATES.ERROR
  ) {
    emit('mark-unavailable', activeItem.value.id)
  }
}

function switchNextClip() {
  if (props.playableRecords.length === 0) return
  const idx = props.playableRecords.findIndex((r) => r.id === activeItem.value?.id)
  const nextIdx = idx >= 0 ? (idx + 1) % props.playableRecords.length : 0
  currentIndex.value = nextIdx
  emit('select-record', props.playableRecords[nextIdx])
}

watch(
  () => activeItem.value?.id,
  () => {
    loadActiveClip()
  }
)

onMounted(() => {
  unsub = playerManager.subscribe((s) => {
    playerState.value = s
  })
  if (activeItem.value) {
    loadActiveClip()
  }
})

onUnmounted(() => {
  unsub?.()
  playerManager.cleanup()
})
</script>

<template>
  <div class="aq-stage-grid">
    <!-- LEFT SIDEBAR (Matches Reference Image 1) -->
    <aside class="aq-col-left">
      <div class="aq-panel">
        <div class="aq-panel-label">SCORE</div>
        <div class="aq-score-num">0</div>
        <div class="aq-muted">Phase 1 layout shell</div>
      </div>

      <div class="aq-mini-pair">
        <div class="aq-panel">
          <div class="aq-panel-label">STREAK</div>
          <div class="aq-mini-num">0</div>
        </div>
        <div class="aq-panel">
          <div class="aq-panel-label">CORRECT</div>
          <div class="aq-mini-num">0/0</div>
        </div>
      </div>

      <div class="aq-panel-label" style="margin-top: 4px;">HINTS (PHASE 2)</div>
      <div class="aq-hint-box">
        <strong>50:50</strong>
        <small>Remove two incorrect answers</small>
      </div>
      <div class="aq-hint-box">
        <strong>LYRICS HINT</strong>
        <small>Reveal a prepared lyric clue</small>
      </div>
    </aside>

    <!-- CENTER STAGE: 16:9 VIDEO PLAYER + QUESTION + 2x2 ANSWER SHELL -->
    <main class="aq-col-center">
      <div class="aq-video-box">
        <div
          v-show="activeItem?.videoSourceType === 'youtube' && playerState.status !== 'error' && playerState.status !== 'unavailable'"
          ref="ytHostRef"
          class="aq-video-media"
        ></div>

        <video
          v-show="activeItem?.videoSourceType !== 'youtube' && playerState.status !== 'error' && playerState.status !== 'unavailable'"
          ref="mp4VideoRef"
          class="aq-video-media"
          playsinline
        ></video>

        <!-- Empty Catalog Overlay -->
        <div v-if="!activeItem" class="aq-video-overlay-state">
          <div style="font-size: 32px;">🎬</div>
          <h3 style="margin: 8px 0 4px;">No Verified Video Loaded</h3>
          <p class="aq-muted" style="max-width: 420px; margin-bottom: 14px;">
            Add a YouTube or direct MP4/WebM video source in Setup to test real clip playback.
          </p>
          <button class="aq-btn aq-btn-primary" @click="$emit('back-home')">
            ← Go to Setup & Add Media
          </button>
        </div>

        <!-- Loading Overlay -->
        <div v-else-if="playerState.status === 'loading'" class="aq-video-overlay-state">
          <div class="aq-spinner"></div>
          <p>Loading clip ({{ activeItem.clipStart }}s · {{ activeItem.clipDuration }}s)...</p>
        </div>

        <!-- Playback Error / Embed-Blocked Unavailable State (No static image substitution) -->
        <div
          v-else-if="playerState.status === 'error' || playerState.status === 'unavailable'"
          class="aq-video-overlay-state"
        >
          <div style="font-size: 28px;">⚠</div>
          <h3 style="margin: 6px 0 4px;">
            {{ playerState.status === 'unavailable' ? 'Video Unavailable for Embed' : 'Playback Error' }}
          </h3>
          <p class="aq-muted" style="max-width: 440px; margin-bottom: 12px;">
            {{ playerState.errorMessage }}
          </p>
          <div style="display: flex; gap: 8px; flex-wrap: wrap; justify-content: center;">
            <button class="aq-btn aq-btn-secondary aq-btn-sm" @click="loadActiveClip">↻ Retry</button>
            <a
              v-if="activeItem?.videoUrl"
              :href="activeItem.videoUrl"
              target="_blank"
              rel="noopener noreferrer"
              class="aq-btn aq-btn-ghost aq-btn-sm"
            >
              ↗ Open Source URL
            </a>
          </div>
        </div>

        <!-- Video Bottom Bar -->
        <div v-if="activeItem" class="aq-video-bar">
          <div>
            ▶ {{ playerState.status.toUpperCase() }} ·
            {{ activeItem.title }} ({{ activeItem.clipStart }}s–{{ activeItem.clipStart + activeItem.clipDuration }}s)
          </div>
          <div class="aq-video-bar-right">
            <button class="aq-btn aq-btn-ghost aq-btn-sm" @click="playerManager.toggleMute()">
              {{ playerState.muted ? '🔇' : '🔊' }}
            </button>
            <button class="aq-btn aq-btn-ghost aq-btn-sm" @click="playerManager.replaySegment()">
              ↻ Replay
            </button>
            <button
              v-if="playableRecords.length > 1"
              class="aq-btn aq-btn-secondary aq-btn-sm"
              @click="switchNextClip"
            >
              Next Clip →
            </button>
          </div>
        </div>
      </div>

      <h2 class="aq-question-title">
        {{ activeItem ? `Now Testing: ${activeItem.title}` : 'Central 16:9 Music Video Stage' }}
      </h2>

      <div class="aq-choices-2x2">
        <div v-for="(letter, i) in ['A', 'B', 'C', 'D']" :key="letter" class="aq-choice-tile">
          <span class="aq-choice-key">{{ letter }}</span>
          <span class="aq-muted">Answer Choice {{ i + 1 }} (Phase 2)</span>
        </div>
      </div>
    </main>

    <!-- RIGHT SIDEBAR: PROGRESS GRID & PERSONAL STATS -->
    <aside class="aq-col-right">
      <div class="aq-panel">
        <div class="aq-panel-label">PROGRESS</div>
        <div class="aq-progress-grid">
          <div
            v-for="n in 20"
            :key="n"
            class="aq-progress-cell"
            :class="{ current: n === 1 }"
          >
            {{ n }}
          </div>
        </div>
      </div>

      <div class="aq-panel">
        <div class="aq-panel-label">PERSONAL STATS</div>
        <div class="aq-stat-list">
          <div class="aq-stat-row"><span>Personal Best</span><b>0</b></div>
          <div class="aq-stat-row"><span>Total Correct</span><b>0</b></div>
          <div class="aq-stat-row"><span>Accuracy</span><b>0%</b></div>
          <div class="aq-stat-row"><span>Best Streak</span><b>0</b></div>
          <div class="aq-stat-row"><span>Avg Time</span><b>0.0s</b></div>
        </div>
      </div>

      <div v-if="preloadedMeta" class="aq-panel">
        <div class="aq-panel-label">PRELOADED NEXT META</div>
        <p class="aq-muted" style="margin-top: 6px; font-size: 12px;">
          Type: {{ preloadedMeta.sourceType.toUpperCase() }} · Start: {{ preloadedMeta.clipStart }}s
          (metadata only, not playing)
        </p>
      </div>
    </aside>
  </div>
</template>
