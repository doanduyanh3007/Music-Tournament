<script setup>
import { computed } from 'vue'

const props = defineProps({
  summary: { type: Object, required: true }
})

const emit = defineEmits(['play-again', 'review-incorrect', 'back-to-menu'])

const hasIncorrect = computed(() => (props.summary?.incorrectQuestions?.length || 0) > 0)
</script>

<template>
  <div class="aq-result-shell">
    <section class="aq-card aq-result-hero">
      <div class="aq-eyebrow">SESSION COMPLETE</div>
      <h2 class="aq-title-xl">Final Results</h2>

      <div class="aq-result-score-banner">
        <div class="aq-score-block">
          <span>TOTAL SCORE</span>
          <strong>{{ (summary.totalScore || 0).toLocaleString() }}</strong>
        </div>
        <div class="aq-score-split">
          <div><span>Music Quiz Points:</span> <b>{{ (summary.quizPoints || 0).toLocaleString() }}</b></div>
          <div><span>Special Challenge Bonus:</span> <b class="aq-accent-text">+{{ (summary.challengeBonus || 0).toLocaleString() }}</b></div>
        </div>
      </div>

      <div class="aq-result-metrics-grid">
        <div class="aq-metric-card">
          <span>Accuracy</span>
          <strong>{{ summary.accuracy }}%</strong>
        </div>
        <div class="aq-metric-card">
          <span>Correct</span>
          <strong style="color: #4ade80;">{{ summary.correctCount }}</strong>
        </div>
        <div class="aq-metric-card">
          <span>Incorrect</span>
          <strong style="color: #fb7185;">{{ summary.incorrectCount }}</strong>
        </div>
        <div class="aq-metric-card">
          <span>Unanswered</span>
          <strong style="color: #94a3b8;">{{ summary.unansweredCount }}</strong>
        </div>
        <div class="aq-metric-card">
          <span>Best Streak</span>
          <strong style="color: #facc15;">{{ summary.bestStreak }}</strong>
        </div>
        <div class="aq-metric-card">
          <span>Avg Response Time</span>
          <strong>{{ summary.averageResponseTime }}s</strong>
        </div>
        <div class="aq-metric-card">
          <span>Challenges Passed</span>
          <strong>{{ summary.challengesPassed }} / {{ summary.challengesTotal }}</strong>
        </div>
        <div class="aq-metric-card">
          <span>Challenge Rate</span>
          <strong>{{ summary.challengeCompletionRate }}%</strong>
        </div>
      </div>

      <!-- Performance by Difficulty -->
      <div class="aq-diff-breakdown">
        <h3>Performance by Difficulty</h3>
        <div class="aq-diff-cards">
          <div v-for="(bucket, level) in summary.byDifficulty" :key="level" class="aq-diff-stat-card">
            <div class="aq-diff-stat-top">
              <span class="aq-diff-badge" :class="'diff-' + level.toLowerCase()">{{ level }}</span>
              <b>{{ bucket.accuracy }}%</b>
            </div>
            <p class="aq-muted">{{ bucket.correct }} / {{ bucket.total }} correct</p>
          </div>
        </div>
      </div>

      <div class="aq-result-actions">
        <button class="aq-btn aq-btn-primary aq-btn-lg" @click="$emit('play-again')">↻ Play Again</button>
        <button
          v-if="hasIncorrect"
          class="aq-btn aq-btn-secondary aq-btn-lg"
          @click="$emit('review-incorrect')"
        >
          🎧 Review Incorrect Answers ({{ summary.incorrectQuestions.length }})
        </button>
        <button class="aq-btn aq-btn-ghost aq-btn-lg" @click="$emit('back-to-menu')">
          ⌂ Return to Main Menu
        </button>
      </div>
    </section>
  </div>
</template>
