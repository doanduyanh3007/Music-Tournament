<script setup>
import { ref, onUnmounted, nextTick } from 'vue'
import { VideoPlayerManager } from '../../quiz/VideoPlayerManager.js'

const props = defineProps({
  incorrectQuestions: { type: Array, default: () => [] }
})

const emit = defineEmits(['practice-missed', 'back'])

const playerManager = new VideoPlayerManager()
const activeReplayId = ref(null)
const replayYtRef = ref(null)
const replayMp4Ref = ref(null)
const replayState = ref({ status: 'idle', errorMessage: '' })

const unsub = playerManager.subscribe((s) => {
  replayState.value = s
})

async function replayClip(item) {
  if (activeReplayId.value === item.questionId) {
    playerManager.cleanup()
    activeReplayId.value = null
    return
  }
  activeReplayId.value = item.questionId
  await nextTick()
  const song = item.song
  await playerManager.loadAndPlay({
    containerEl: replayYtRef.value,
    videoEl: replayMp4Ref.value,
    url: song.videoUrl,
    sourceType: song.videoSourceType || 'youtube',
    clipStart: song.clipStart || 0,
    clipDuration: song.clipDuration || 20
  })
}

function practiceAllMissed() {
  const uniqueSongs = []
  const seen = new Set()
  for (const item of props.incorrectQuestions) {
    if (item.song && !seen.has(item.song.id)) {
      seen.add(item.song.id)
      uniqueSongs.push(item.song)
    }
  }
  emit('practice-missed', uniqueSongs)
}

onUnmounted(() => {
  unsub()
  playerManager.cleanup()
})
</script>

<template>
  <div class="aq-review-shell">
    <div class="aq-card">
      <div class="aq-card-header">
        <div>
          <p class="aq-eyebrow">POST-SESSION REVIEW</p>
          <h2 class="aq-title-xl">Incorrect & Unanswered Songs ({{ incorrectQuestions.length }})</h2>
        </div>
        <div class="aq-header-actions">
          <button
            v-if="incorrectQuestions.length > 0"
            class="aq-btn aq-btn-primary"
            @click="practiceAllMissed"
          >
            🎯 Practice Missed Songs
          </button>
          <button class="aq-btn aq-btn-ghost" @click="$emit('back')">← Back</button>
        </div>
      </div>

      <p v-if="incorrectQuestions.length === 0" class="aq-muted">
        Flawless run! You did not miss any songs in this session.
      </p>

      <!-- Active Replay Video Stage -->
      <div v-if="activeReplayId" class="aq-replay-stage">
        <div class="aq-video-frame aq-video-frame-sm">
          <div ref="replayYtRef" class="aq-media-layer"></div>
          <video ref="replayMp4Ref" class="aq-media-layer" playsinline controls></video>
          <div v-if="replayState.status === 'error'" class="aq-player-error-overlay">
            <p>{{ replayState.errorMessage }}</p>
          </div>
        </div>
      </div>

      <div class="aq-review-list">
        <div v-for="item in incorrectQuestions" :key="item.questionId" class="aq-review-row">
          <div class="aq-review-meta">
            <div class="aq-review-top">
              <span class="aq-badge" :class="item.status === 'unanswered' ? 'aq-badge-muted' : 'aq-badge-pink'">
                Q{{ item.questionNumber }} · {{ item.status.toUpperCase() }}
              </span>
              <span class="aq-diff-badge" :class="'diff-' + (item.difficultyLevel || 'Normal').toLowerCase()">
                {{ item.difficultyLevel }}
              </span>
            </div>
            <h3>{{ item.song.title }}</h3>
            <p class="aq-muted">
              Anime: <b>{{ item.song.animeTitle }}</b> · Artist: <b>{{ item.song.artist }}</b> · {{ item.song.category }}
            </p>
            <p class="aq-review-answers">
              <span>Your answer: <b style="color: #fb7185;">{{ item.selectedAnswer || '(Timed out)' }}</b></span>
              <span>Correct answer: <b style="color: #4ade80;">{{ item.correctAnswer }}</b></span>
            </p>
          </div>

          <div class="aq-review-actions">
            <button class="aq-btn aq-btn-secondary" @click="replayClip(item)">
              {{ activeReplayId === item.questionId ? '⏹ Stop Clip' : '▶ Replay Clip' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
