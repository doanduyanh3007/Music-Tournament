<script setup>
import { ref, computed } from 'vue'

const props = defineProps({
  summary: { type: Object, required: true }
})

const emit = defineEmits(['practice-songs', 'reset-stats', 'back'])

const tab = ref('overview') // 'overview' | 'collection' | 'missed'
const filterStatus = ref('all')

const filteredCollection = computed(() => {
  const list = props.summary?.collection || []
  if (filterStatus.value === 'identified') return list.filter((s) => s.correctCount > 0)
  if (filterStatus.value === 'missed') return list.filter((s) => s.incorrectCount > 0)
  if (filterStatus.value === 'unanswered') return list.filter((s) => s.unansweredCount > 0)
  return list
})

function practiceTopMissed() {
  const songs = (props.summary?.missedSongs || []).slice(0, 20).map((s) => ({
    id: s.songId,
    title: s.title,
    animeTitle: s.animeTitle,
    artist: s.artist,
    category: s.category,
    videoUrl: s.videoUrl,
    videoSourceType: s.videoSourceType || 'youtube',
    clipStart: s.clipStart || 0,
    clipDuration: s.clipDuration || 20
  }))
  if (songs.length > 0) emit('practice-songs', songs)
}
</script>

<template>
  <div class="aq-stats-shell">
    <div class="aq-card">
      <div class="aq-card-header">
        <div>
          <p class="aq-eyebrow">SINGLE-PLAYER PROFILE</p>
          <h2 class="aq-title-xl">Personal Statistics & Song Collection</h2>
        </div>
        <div class="aq-header-actions">
          <button class="aq-btn aq-btn-ghost" @click="$emit('back')">← Main Menu</button>
        </div>
      </div>

      <div class="aq-tab-bar">
        <button class="aq-tab-btn" :class="{ active: tab === 'overview' }" @click="tab = 'overview'">Overview & Personal Best</button>
        <button class="aq-tab-btn" :class="{ active: tab === 'collection' }" @click="tab = 'collection'">
          Song Collection ({{ summary.collection?.length || 0 }})
        </button>
        <button class="aq-tab-btn" :class="{ active: tab === 'missed' }" @click="tab = 'missed'">
          Most Missed ({{ summary.missedSongs?.length || 0 }})
        </button>
      </div>

      <!-- TAB: OVERVIEW -->
      <div v-if="tab === 'overview'" class="aq-stats-body">
        <div class="aq-result-metrics-grid">
          <div class="aq-metric-card">
            <span>Personal Best Score</span>
            <strong style="color: #facc15;">{{ (summary.personalBest?.highestSessionScore || 0).toLocaleString() }}</strong>
          </div>
          <div class="aq-metric-card">
            <span>Highest Accuracy</span>
            <strong>{{ summary.personalBest?.highestAccuracy || 0 }}%</strong>
          </div>
          <div class="aq-metric-card">
            <span>Best Streak</span>
            <strong>{{ summary.personalBest?.bestStreak || 0 }}</strong>
          </div>
          <div class="aq-metric-card">
            <span>Sessions Completed</span>
            <strong>{{ summary.lifetime?.sessionsCompleted || 0 }}</strong>
          </div>
          <div class="aq-metric-card">
            <span>Lifetime Accuracy</span>
            <strong>{{ summary.lifetime?.accuracy || 0 }}%</strong>
          </div>
          <div class="aq-metric-card">
            <span>Total Correct</span>
            <strong style="color: #4ade80;">{{ summary.lifetime?.totalCorrect || 0 }}</strong>
          </div>
          <div class="aq-metric-card">
            <span>Avg Response Time</span>
            <strong>{{ summary.lifetime?.averageResponseTime || 0 }}s</strong>
          </div>
          <div class="aq-metric-card">
            <span>Challenge Pass Rate</span>
            <strong>{{ summary.lifetime?.challengeCompletionRate || 0 }}%</strong>
          </div>
        </div>

        <div class="aq-diff-breakdown">
          <h3>Performance by Difficulty</h3>
          <div class="aq-diff-cards">
            <div v-for="(bucket, level) in summary.personalBest?.bestByDifficulty" :key="level" class="aq-diff-stat-card">
              <div class="aq-diff-stat-top">
                <span class="aq-diff-badge" :class="'diff-' + level.toLowerCase()">{{ level }}</span>
                <b>{{ bucket.total > 0 ? Math.round((bucket.correct / bucket.total) * 100) : 0 }}%</b>
              </div>
              <p class="aq-muted">{{ bucket.correct }} / {{ bucket.total }} correct lifetime</p>
            </div>
          </div>
        </div>

        <div style="margin-top: 20px; display: flex; justify-content: flex-end;">
          <button class="aq-btn aq-btn-ghost" @click="$emit('reset-stats')">Reset Personal Stats</button>
        </div>
      </div>

      <!-- TAB: COLLECTION -->
      <div v-else-if="tab === 'collection'" class="aq-stats-body">
        <div class="aq-pill-row" style="margin-bottom: 14px;">
          <button
            v-for="f in [
              { id: 'all', label: 'All Played' },
              { id: 'identified', label: 'Identified' },
              { id: 'missed', label: 'Incorrect' },
              { id: 'unanswered', label: 'Unanswered' }
            ]"
            :key="f.id"
            class="aq-select-pill"
            :class="{ active: filterStatus === f.id }"
            @click="filterStatus = f.id"
          >
            {{ f.label }}
          </button>
        </div>

        <p v-if="filteredCollection.length === 0" class="aq-muted">No songs recorded in this category yet. Play a session to build your collection!</p>

        <div class="aq-collection-list">
          <div v-for="item in filteredCollection" :key="item.songId" class="aq-collection-row">
            <div>
              <b>{{ item.title }}</b>
              <p class="aq-muted">{{ item.animeTitle }} · {{ item.artist }} ({{ item.category }})</p>
            </div>
            <div class="aq-collection-counts">
              <span class="aq-pill-ok">✓ {{ item.correctCount }}</span>
              <span class="aq-pill-err">✕ {{ item.incorrectCount }}</span>
              <span class="aq-pill-wait">⏱ {{ item.unansweredCount }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- TAB: MOST MISSED -->
      <div v-else class="aq-stats-body">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px;">
          <p class="aq-muted">Songs you missed or timed out on most often.</p>
          <button
            v-if="summary.missedSongs?.length > 0"
            class="aq-btn aq-btn-primary"
            @click="practiceTopMissed"
          >
            🎯 Practice Missed Songs
          </button>
        </div>

        <p v-if="!summary.missedSongs?.length" class="aq-muted">No missed songs recorded yet.</p>

        <div class="aq-collection-list">
          <div v-for="item in summary.missedSongs" :key="item.songId" class="aq-collection-row">
            <div>
              <b>{{ item.title }}</b>
              <p class="aq-muted">{{ item.animeTitle }} · {{ item.artist }}</p>
            </div>
            <div class="aq-collection-counts">
              <span class="aq-pill-err">Missed {{ item.incorrectCount + item.unansweredCount }}x</span>
              <span class="aq-pill-ok">✓ {{ item.correctCount }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
