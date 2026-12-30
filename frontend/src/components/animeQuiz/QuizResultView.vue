<script setup>
import { ref, nextTick, onUnmounted } from 'vue'
import { VideoPlayerManager } from '../../animeQuiz/VideoPlayerManager.js'

const props = defineProps({
  summary: { type: Object, required: true },
  initialReviewOnly: { type: Boolean, default: false }
})

const emit = defineEmits(['play-again', 'practice-missed', 'back-home'])

const showReview = ref(props.initialReviewOnly)
const activeReplayId = ref(null)
const replayYtRef = ref(null)
const replayMp4Ref = ref(null)
const playerManager = new VideoPlayerManager()
const replayState = ref(playerManager.getState())
const unsub = playerManager.subscribe((s) => { replayState.value = s })

async function toggleReplay(item) {
  if (activeReplayId.value === item.questionId) {
    playerManager.cleanup()
    activeReplayId.value = null
    return
  }
  activeReplayId.value = item.questionId
  await nextTick()
  await playerManager.loadAndPlay({
    containerEl: replayYtRef.value,
    videoEl: replayMp4Ref.value,
    url: item.song.videoUrl,
    sourceType: item.song.videoSourceType,
    clipStart: item.song.clipStart,
    clipDuration: item.song.clipDuration,
    segments: item.song.segments,
    availabilityStatus: item.song.availabilityStatus
  })
}

onUnmounted(() => {
  unsub()
  playerManager.cleanup()
})
</script>

<template>
  <div class="aq-result-wrap">
    <section v-if="!showReview" class="aq-panel">
      <p class="aq-eyebrow">SESSION COMPLETE</p>
      <h2 class="aq-title-lg">Quiz Results</h2>

      <div class="aq-result-score-box">
        <div>
          <span class="aq-panel-label">TOTAL SCORE</span>
          <div class="aq-score-num">{{ ((summary.quizScore || 0) + (summary.challengeBonus || 0)).toLocaleString() }}</div>
        </div>
        <div class="aq-muted" style="text-align: right;">
          <div>Quiz Score: <b>{{ (summary.quizScore || 0).toLocaleString() }}</b></div>
          <div>Challenge Bonus: <b style="color: #fde047;">+{{ (summary.challengeBonus || 0).toLocaleString() }}</b></div>
          <div>Challenges Passed: <b>{{ summary.challengesPassed || 0 }} / {{ summary.challengesTotal || 0 }}</b></div>
        </div>
      </div>

      <div class="aq-result-grid">
        <div class="aq-stat-card"><span>Correct</span><b style="color: #86efac;">{{ summary.correctCount }}</b></div>
        <div class="aq-stat-card"><span>Incorrect</span><b style="color: #fda4af;">{{ summary.incorrectCount }}</b></div>
        <div class="aq-stat-card"><span>Unanswered</span><b>{{ summary.unansweredCount }}</b></div>
        <div class="aq-stat-card"><span>Accuracy</span><b>{{ summary.accuracy }}%</b></div>
        <div class="aq-stat-card"><span>Best Streak</span><b style="color: #facc15;">{{ summary.bestStreak }}</b></div>
        <div class="aq-stat-card"><span>Avg Response</span><b>{{ summary.averageResponseTime }}s</b></div>
      </div>

      <div v-if="summary.byDifficulty" style="margin-top: 18px;">
        <div class="aq-panel-label" style="margin-bottom: 10px;">DIFFICULTY BREAKDOWN</div>
        <div class="aq-diff-grid">
          <div v-for="(bucket, level) in summary.byDifficulty" :key="level" class="aq-stat-card">
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <span class="aq-diff-pill" :class="'diff-' + level.toLowerCase()">{{ level }}</span>
              <b>{{ bucket.accuracy }}%</b>
            </div>
            <p class="aq-muted" style="margin-top: 6px;">{{ bucket.correct }} / {{ bucket.total }} correct</p>
          </div>
        </div>
      </div>

      <div style="display: flex; gap: 10px; flex-wrap: wrap; margin-top: 20px;">
        <button type="button" class="aq-btn aq-btn-primary" @click="$emit('play-again')">
          ↻ Play Again
        </button>
        <button
          type="button"
          class="aq-btn aq-btn-secondary"
          :disabled="(summary.incorrectQuestions?.length || 0) === 0"
          @click="showReview = true"
        >
          🎧 Review Incorrect Answers ({{ summary.incorrectQuestions?.length || 0 }})
        </button>
        <button type="button" class="aq-btn aq-btn-ghost" @click="$emit('back-home')">
          ⌂ Return to Anime Music Quiz Home
        </button>
      </div>
    </section>

    <section v-else class="aq-panel">
      <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 10px;">
        <div>
          <p class="aq-eyebrow">INCORRECT & UNANSWERED REVIEW</p>
          <h2 class="aq-title-lg">Missed Questions ({{ summary.incorrectQuestions?.length || 0 }})</h2>
        </div>
        <div style="display: flex; gap: 8px; flex-wrap: wrap;">
          <button
            v-if="summary.incorrectQuestions?.length > 0"
            type="button"
            class="aq-btn aq-btn-primary aq-btn-sm"
            @click="$emit('practice-missed', summary.incorrectQuestions)"
          >
            🎯 Practice Missed Questions
          </button>
          <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="playerManager.cleanup(); initialReviewOnly ? $emit('back-home') : (showReview = false)">
            ← Back
          </button>
        </div>
      </div>

      <div v-if="activeReplayId" class="aq-video-box" style="max-width: 620px; margin: 16px auto;">
        <div ref="replayYtRef" class="aq-video-media"></div>
        <video ref="replayMp4Ref" class="aq-video-media" playsinline controls></video>
        <div v-if="replayState.status === 'error' || replayState.status === 'unavailable'" class="aq-video-overlay-state">
          <p>{{ replayState.errorMessage }}</p>
        </div>
      </div>

      <div class="aq-source-list" style="max-height: 440px;">
        <div v-for="item in summary.incorrectQuestions" :key="item.questionId" class="aq-source-item">
          <div>
            <b>Q{{ item.questionNumber }} · {{ item.song.title }}</b>
            <p class="aq-muted" style="font-size: 12px; margin-top: 2px;">
              {{ item.song.animeTitle || 'Anime TBA' }} · {{ item.song.artist || 'Artist TBA' }} ·
              Status: <b>{{ item.status }}</b> ·
              Your answer: <span style="color: #fda4af;">{{ item.selectedAnswer || '(None)' }}</span> ·
              Correct: <span style="color: #86efac;">{{ item.correctAnswer }}</span>
            </p>
          </div>
          <button type="button" class="aq-btn aq-btn-secondary aq-btn-sm" @click="toggleReplay(item)">
            {{ activeReplayId === item.questionId ? '⏹ Stop' : '▶ Replay' }}
          </button>
        </div>
      </div>
    </section>
  </div>
</template>
