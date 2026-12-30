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

let unsub = null

const activeItem = computed(() => {
  if (props.selectedRecord) return props.selectedRecord
  return props.playableRecords[currentIndex.value] || null
})

async function loadActiveClip() {
  if (!activeItem.value) {
    playerManager.cleanup()
    return
  }

  await nextTick()
  await playerManager.loadAndPlay({
    containerEl: ytHostRef.value,
    videoEl: mp4VideoRef.value,
    url: activeItem.value.videoUrl,
    sourceType: activeItem.value.videoSourceType,
    clipStart: activeItem.value.clipStart,
    clipDuration: activeItem.value.clipDuration,
    segments: activeItem.value.segments,
    availabilityStatus: activeItem.value.availabilityStatus
  })

  if (
    playerState.value.status === PLAYER_STATES.UNAVAILABLE ||
    playerState.value.status === PLAYER_STATES.ERROR
  ) {
    emit('mark-unavailable', activeItem.value.id)
  }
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
  <div class="aq-result-wrap">
    <section class="aq-panel">
      <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 10px; margin-bottom: 14px;">
        <div>
          <p class="aq-eyebrow">CLIP VERIFICATION STAGE</p>
          <h2 class="aq-title-lg">{{ activeItem ? activeItem.title : 'No Song Selected' }}</h2>
          <p v-if="activeItem" class="aq-muted">
            {{ activeItem.animeTitle || 'Anime TBA' }} · {{ activeItem.artist || 'Artist TBA' }}
          </p>
        </div>
        <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="$emit('back-home')">
          ← Back to Setup & Library
        </button>
      </div>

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

        <div v-if="!activeItem" class="aq-video-overlay-state">
          <p class="aq-muted">Select any verified song in Setup & Library to test its clip playback.</p>
        </div>

        <div v-else-if="playerState.status === 'loading'" class="aq-video-overlay-state">
          <div class="aq-spinner"></div>
          <p>Loading clip ({{ playerState.clipStart }}s · {{ playerState.clipDuration }}s)...</p>
        </div>

        <div
          v-else-if="playerState.status === 'error' || playerState.status === 'unavailable'"
          class="aq-video-overlay-state"
        >
          <div style="font-size: 28px;">⚠</div>
          <h3 style="margin: 6px 0 4px;">
            {{ playerState.status === 'unavailable' ? 'Video Unavailable for Embed' : 'Playback Error' }}
          </h3>
          <p class="aq-muted" style="max-width: 440px; margin-bottom: 12px;">{{ playerState.errorMessage }}</p>
          <button type="button" class="aq-btn aq-btn-secondary aq-btn-sm" @click="loadActiveClip">↻ Retry</button>
        </div>
      </div>

      <div v-if="activeItem" class="aq-external-player-bar" style="margin-top: 12px;">
        <div class="aq-muted" style="font-size: 12px;">
          ▶ {{ playerState.status.toUpperCase() }} · {{ playerState.clipStart }}s–{{ playerState.clipStart + playerState.clipDuration }}s
        </div>
        <div class="aq-video-bar-right">
          <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="playerManager.toggleMute()">
            {{ playerState.muted || playerState.volume === 0 ? '🔇' : '🔊' }}
          </button>
          <input
            type="range"
            min="0"
            max="100"
            :value="playerState.volume"
            class="aq-vol-range"
            @input="playerManager.setVolume($event.target.value)"
          />
          <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="playerManager.replaySegment()">
            ↻ Replay
          </button>
        </div>
      </div>
    </section>
  </div>
</template>
