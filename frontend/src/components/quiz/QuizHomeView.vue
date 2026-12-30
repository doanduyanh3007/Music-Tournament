<script setup>
import { ref, computed } from 'vue'
import { CHALLENGE_PRESETS, QUESTION_TYPES } from '../../quiz/types.js'

const props = defineProps({
  songsCount: { type: Number, default: 0 },
  availableSongsCount: { type: Number, default: 0 },
  savedSession: { type: Object, default: null },
  personalSummary: { type: Object, default: null },
  micPermission: { type: String, default: 'prompt' }, // 'prompt' | 'granted' | 'denied'
  cameraPermission: { type: String, default: 'prompt' }
})

const emit = defineEmits([
  'start-session',
  'resume-session',
  'discard-session',
  'request-mic',
  'request-camera',
  'navigate'
])

const lengthMode = ref(20) // 20 | 50 | 100 | 'custom'
const customLength = ref(30)
const questionCategoryMode = ref('MIXED')
const answerTime = ref(30)
const challengePreset = ref(CHALLENGE_PRESETS.NORMAL)
const micEnabled = ref(props.micPermission === 'granted')
const cameraEnabled = ref(props.cameraPermission === 'granted')

const resolvedQuestionCount = computed(() => {
  if (lengthMode.value === 'custom') {
    return Math.max(1, Math.min(300, Number(customLength.value) || 25))
  }
  return lengthMode.value
})

const estimatedSpecialRounds = computed(() => {
  const n = resolvedQuestionCount.value
  if (challengePreset.value === CHALLENGE_PRESETS.OFF || n < 4) return 0
  if (challengePreset.value === CHALLENGE_PRESETS.LIGHT) return Math.max(1, Math.round(n / 18))
  if (challengePreset.value === CHALLENGE_PRESETS.CHAOS) return Math.max(1, Math.round(n / 5))
  return Math.max(1, Math.round(n / 10))
})

async function toggleMic() {
  if (!micEnabled.value) {
    emit('request-mic', (granted) => {
      micEnabled.value = granted
    })
  } else {
    micEnabled.value = false
  }
}

async function toggleCamera() {
  if (!cameraEnabled.value) {
    emit('request-camera', (granted) => {
      cameraEnabled.value = granted
    })
  } else {
    cameraEnabled.value = false
  }
}

function launchQuiz() {
  emit('start-session', {
    questionCount: resolvedQuestionCount.value,
    defaultAnswerTime: answerTime.value,
    questionCategoryMode: questionCategoryMode.value,
    challengePreset: challengePreset.value,
    permissions: {
      microphoneEnabled: micEnabled.value,
      cameraEnabled: cameraEnabled.value
    }
  })
}
</script>

<template>
  <div class="aq-home-layout">
    <!-- Resume Interrupted Session Banner -->
    <section v-if="savedSession" class="aq-card aq-resume-banner">
      <div class="aq-resume-info">
        <span class="aq-badge aq-badge-gold">SAVED SESSION</span>
        <div>
          <h3>Paused / Unfinished Session Available</h3>
          <p class="aq-muted">
            Question {{ (savedSession.currentIndex || 0) + 1 }} / {{ savedSession.questions?.length || 0 }}
            · Score: <b>{{ (savedSession.quizScore || 0).toLocaleString() }}</b>
            · Challenge Bonus: <b>+{{ (savedSession.challengeBonusTotal || 0).toLocaleString() }}</b>
          </p>
        </div>
      </div>
      <div class="aq-resume-actions">
        <button class="aq-btn aq-btn-primary" @click="$emit('resume-session')">▶ Resume Session</button>
        <button class="aq-btn aq-btn-ghost" @click="$emit('discard-session')">Discard</button>
      </div>
    </section>

    <div class="aq-home-grid">
      <!-- Left: Main Match Setup -->
      <section class="aq-card aq-setup-card">
        <div class="aq-card-header">
          <div>
            <p class="aq-eyebrow">SINGLE-PLAYER ANIME MUSIC CHALLENGE</p>
            <h2 class="aq-title-xl">Start New Quiz Session</h2>
          </div>
          <span class="aq-pool-pill">{{ availableSongsCount }} / {{ songsCount }} Songs Ready</span>
        </div>

        <!-- Session Length -->
        <div class="aq-field-group">
          <label class="aq-field-label">Session Length (Questions)</label>
          <div class="aq-pill-row">
            <button
              v-for="preset in [20, 50, 100]"
              :key="preset"
              type="button"
              class="aq-select-pill"
              :class="{ active: lengthMode === preset }"
              @click="lengthMode = preset"
            >
              {{ preset }} Songs
            </button>
            <button
              type="button"
              class="aq-select-pill"
              :class="{ active: lengthMode === 'custom' }"
              @click="lengthMode = 'custom'"
            >
              Custom
            </button>
          </div>
          <div v-if="lengthMode === 'custom'" class="aq-custom-count-row">
            <input
              v-model.number="customLength"
              type="number"
              min="1"
              max="300"
              class="aq-input aq-input-sm"
            />
            <span class="aq-muted">Enter 1 to 300 songs (songs reuse different clips & question types when exceeding pool size)</span>
          </div>
        </div>

        <!-- Question Category -->
        <div class="aq-field-group">
          <label class="aq-field-label">Question Category</label>
          <div class="aq-pill-row">
            <button
              v-for="opt in [
                { id: 'MIXED', label: 'Mixed Anime Quiz' },
                { id: QUESTION_TYPES.SONG, label: 'Song Title' },
                { id: QUESTION_TYPES.ANIME, label: 'Anime Series' },
                { id: QUESTION_TYPES.ARTIST, label: 'Artist / Band' },
                { id: QUESTION_TYPES.CATEGORY, label: 'OP / ED / Insert' }
              ]"
              :key="opt.id"
              type="button"
              class="aq-select-pill"
              :class="{ active: questionCategoryMode === opt.id }"
              @click="questionCategoryMode = opt.id"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>

        <!-- Answer Timer & Challenge Frequency -->
        <div class="aq-two-col">
          <div class="aq-field-group">
            <label class="aq-field-label">Default Answer Timer</label>
            <div class="aq-pill-row">
              <button
                v-for="sec in [15, 20, 30, 45]"
                :key="sec"
                type="button"
                class="aq-select-pill"
                :class="{ active: answerTime === sec }"
                @click="answerTime = sec"
              >
                {{ sec }}s
              </button>
            </div>
          </div>

          <div class="aq-field-group">
            <label class="aq-field-label">
              Special Challenge Rounds
              <span class="aq-accent-text">(~{{ estimatedSpecialRounds }} rounds)</span>
            </label>
            <div class="aq-pill-row">
              <button
                v-for="p in [
                  { id: CHALLENGE_PRESETS.LIGHT, label: 'Light' },
                  { id: CHALLENGE_PRESETS.NORMAL, label: 'Normal' },
                  { id: CHALLENGE_PRESETS.CHAOS, label: 'Chaos' },
                  { id: CHALLENGE_PRESETS.OFF, label: 'Off' }
                ]"
                :key="p.id"
                type="button"
                class="aq-select-pill"
                :class="{ active: challengePreset === p.id }"
                @click="challengePreset = p.id"
              >
                {{ p.label }}
              </button>
            </div>
          </div>
        </div>

        <!-- Optional Sensor Monitoring -->
        <div class="aq-sensors-box">
          <div class="aq-sensors-head">
            <div>
              <strong>Optional Special Round Sensors (Local Browser Processing)</strong>
              <p class="aq-muted">
                Camera & microphone data are processed locally in real time and never recorded or uploaded.
                Declined permissions automatically exclude incompatible challenges.
              </p>
            </div>
          </div>
          <div class="aq-sensor-toggles">
            <button
              type="button"
              class="aq-sensor-btn"
              :class="{ active: micEnabled }"
              @click="toggleMic"
            >
              <span>🎤</span>
              <div>
                <b>Microphone (No Singing)</b>
                <small>{{ micEnabled ? 'Enabled · Singing Detection Ready' : 'Disabled · Audio challenges skipped' }}</small>
              </div>
              <span class="aq-toggle-dot">{{ micEnabled ? 'ON' : 'OFF' }}</span>
            </button>

            <button
              type="button"
              class="aq-sensor-btn"
              :class="{ active: cameraEnabled }"
              @click="toggleCamera"
            >
              <span>📷</span>
              <div>
                <b>Webcam (No Dancing / Still / Poker Face)</b>
                <small>{{ cameraEnabled ? 'Enabled · Pose Tracking Ready' : 'Disabled · Pose challenges skipped' }}</small>
              </div>
              <span class="aq-toggle-dot">{{ cameraEnabled ? 'ON' : 'OFF' }}</span>
            </button>
          </div>
        </div>

        <div class="aq-launch-row">
          <button
            class="aq-btn aq-btn-primary aq-btn-lg"
            :disabled="availableSongsCount === 0"
            @click="launchQuiz"
          >
            ▶ Start {{ resolvedQuestionCount }}-Song Quiz
          </button>
        </div>
      </section>

      <!-- Right: Quick Personal Overview & Shortcuts -->
      <aside class="aq-home-side">
        <div class="aq-card aq-stat-highlight">
          <p class="aq-eyebrow">PERSONAL BEST</p>
          <div class="aq-big-gold">{{ (personalSummary?.personalBest?.highestSessionScore || 0).toLocaleString() }}</div>
          <p class="aq-muted">Highest Session Score</p>

          <div class="aq-mini-stats-grid">
            <div class="aq-mini-stat">
              <span>Accuracy</span>
              <b>{{ personalSummary?.lifetime?.accuracy || 0 }}%</b>
            </div>
            <div class="aq-mini-stat">
              <span>Best Streak</span>
              <b>{{ personalSummary?.personalBest?.bestStreak || 0 }}</b>
            </div>
            <div class="aq-mini-stat">
              <span>Total Correct</span>
              <b>{{ personalSummary?.lifetime?.totalCorrect || 0 }}</b>
            </div>
            <div class="aq-mini-stat">
              <span>Avg Time</span>
              <b>{{ personalSummary?.lifetime?.averageResponseTime || 0 }}s</b>
            </div>
          </div>

          <button class="aq-btn aq-btn-secondary aq-btn-full" @click="$emit('navigate', 'stats')">
            📊 View Full Statistics & Collection
          </button>
        </div>

        <div class="aq-card">
          <p class="aq-eyebrow">CATALOG & TOOLS</p>
          <h3 style="margin: 4px 0 8px;">Song Database Manager</h3>
          <p class="aq-muted" style="margin-bottom: 14px;">
            Add YouTube anime openings/endings or direct MP4 clips, tune timestamps, and inspect automatic difficulty scores.
          </p>
          <button class="aq-btn aq-btn-secondary aq-btn-full" @click="$emit('navigate', 'database')">
            🎵 Manage Song Database ({{ songsCount }})
          </button>
        </div>
      </aside>
    </div>
  </div>
</template>
