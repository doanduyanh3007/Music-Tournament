<script setup>
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from 'vue'
import { VideoPlayerManager } from '../../animeQuiz/VideoPlayerManager.js'
import { SESSION_STATES } from '../../animeQuiz/QuizEngine.js'
import { CHALLENGE_TYPES, MUSICAL_SECTION_LABELS, PLAYER_STATES } from '../../animeQuiz/types.js'

const props = defineProps({
  sessionState: { type: Object, required: true },
  personalStats: { type: Object, default: null },
  engine: { type: Object, required: true }
})

const emit = defineEmits(['exit-home', 'mark-unavailable'])

const playerManager = new VideoPlayerManager()
const playerState = ref(playerManager.getState())
const ytHostRef = ref(null)
const mp4VideoRef = ref(null)

let unsubPlayer = null

const currentQ = computed(() => props.sessionState?.currentQuestion || null)
const runtime = computed(() => props.sessionState?.runtime || {})
const activeChallenge = computed(() => props.sessionState?.activeChallenge || null)
const status = computed(() => props.sessionState?.status || SESSION_STATES.PLAYING)
const totalQuestions = computed(() => props.sessionState?.questions?.length || 1)
const currentNumber = computed(() => (props.sessionState?.currentIndex || 0) + 1)

const totalAnswered = computed(() =>
  (props.sessionState?.correctCount || 0) +
  (props.sessionState?.incorrectCount || 0) +
  (props.sessionState?.unansweredCount || 0)
)

const sessionAccuracy = computed(() => {
  if (totalAnswered.value === 0) return 0
  return Math.round(((props.sessionState?.correctCount || 0) / totalAnswered.value) * 100)
})

const averageResponseTime = computed(() => {
  const results = props.sessionState?.results || []
  const answered = results.filter((r) => r.status === 'correct' || r.status === 'incorrect')
  if (answered.length === 0) return '0.0'
  const sum = answered.reduce((acc, r) => acc + r.responseTime, 0)
  return (sum / answered.length).toFixed(1)
})

const isTimeLow = computed(() => (runtime.value.timeRemaining || 0) <= 5)

const isShortMemoryStopped = computed(() =>
  activeChallenge.value?.id === CHALLENGE_TYPES.SHORT_MEMORY &&
  playerState.value.status === PLAYER_STATES.ENDED &&
  status.value === SESSION_STATES.PLAYING
)

const canUseFiftyFifty = computed(() =>
  status.value === SESSION_STATES.PLAYING &&
  !runtime.value.locked &&
  (runtime.value.eliminatedChoices?.length || 0) === 0 &&
  (props.sessionState?.hintsRemaining?.fiftyFifty || 0) > 0
)

const canUseLyricsHint = computed(() =>
  status.value === SESSION_STATES.PLAYING &&
  !runtime.value.locked &&
  !runtime.value.lyricsHintRevealed &&
  Boolean(currentQ.value?.hasLyricsHint) &&
  (props.sessionState?.hintsRemaining?.lyricsHint || 0) > 0
)

const lyricsDisabledReason = computed(() => {
  if (!currentQ.value?.hasLyricsHint) return 'No prepared lyric clue for this song'
  if (runtime.value.lyricsHintRevealed) return 'Lyrics clue already revealed'
  if ((props.sessionState?.hintsRemaining?.lyricsHint || 0) <= 0) return 'No Lyrics Hints left in session'
  return 'Reveal a prepared lyric clue (-35% speed bonus)'
})

async function mountCurrentVideo() {
  if (!currentQ.value || status.value !== SESSION_STATES.PLAYING) return
  await nextTick()

  if (props.sessionState?.nextQuestionMeta) {
    playerManager.preloadNextMetadata({
      id: props.sessionState.nextQuestionMeta.id,
      videoUrl: props.sessionState.questions[props.sessionState.currentIndex + 1]?.songSnapshot?.videoUrl,
      videoSourceType: props.sessionState.nextQuestionMeta.sourceType,
      clipStart: props.sessionState.nextQuestionMeta.clipStart,
      clipDuration: props.sessionState.nextQuestionMeta.clipDuration,
      segments: props.sessionState.questions[props.sessionState.currentIndex + 1]?.segments
    })
  }

  const song = currentQ.value.songSnapshot
  const ch = activeChallenge.value

  const activeSegments = ch?.clipDurationOverride
    ? [{
        start: currentQ.value.clipStart,
        duration: ch.clipDurationOverride,
        label: currentQ.value.musicalSection
      }]
    : currentQ.value.segments

  await playerManager.loadAndPlay({
    containerEl: ytHostRef.value,
    videoEl: mp4VideoRef.value,
    url: song?.videoUrl,
    sourceType: song?.videoSourceType,
    clipStart: currentQ.value.clipStart,
    clipDuration: ch?.clipDurationOverride || currentQ.value.clipDuration,
    segments: activeSegments,
    availabilityStatus: song?.availabilityStatus
  })

  if (
    playerState.value.status === PLAYER_STATES.UNAVAILABLE ||
    playerState.value.status === PLAYER_STATES.ERROR
  ) {
    emit('mark-unavailable', song?.id)
  }

  props.engine.startTimer()
}

watch(
  () => [props.sessionState?.currentIndex, props.sessionState?.status],
  async ([idx, st], [prevIdx, prevSt]) => {
    if (st === SESSION_STATES.CHALLENGE_INTRO) {
      playerManager.cleanup()
      props.engine.stopTimer()
    } else if (st === SESSION_STATES.PLAYING && (idx !== prevIdx || prevSt !== SESSION_STATES.PLAYING)) {
      if (prevSt === SESSION_STATES.PAUSED && idx === prevIdx) {
        playerManager.resume()
        props.engine.startTimer()
      } else {
        await mountCurrentVideo()
      }
    } else if (st === SESSION_STATES.PAUSED) {
      playerManager.pause()
      props.engine.stopTimer()
    } else if (st === SESSION_STATES.FEEDBACK) {
      playerManager.pause()
    } else if (st === SESSION_STATES.COMPLETED) {
      playerManager.cleanup()
      props.engine.stopTimer()
    }
  },
  { immediate: true }
)

function selectChoice(choice) {
  if (status.value !== SESSION_STATES.PLAYING || runtime.value.locked) return
  if (runtime.value.eliminatedChoices?.includes(choice)) return
  props.engine.submitAnswer(choice)
}

function handleNext() {
  playerManager.cleanup()
  props.engine.nextQuestion()
}

function handleSkip() {
  if (status.value !== SESSION_STATES.PLAYING || runtime.value.locked) return
  props.engine.skipQuestion()
}

function togglePause() {
  if (status.value === SESSION_STATES.PAUSED) {
    props.engine.resumeSession()
  } else if (status.value === SESSION_STATES.PLAYING) {
    props.engine.pauseSession()
  }
}

function handleStartChallenge() {
  props.engine.beginChallengeRound()
}

function getChoiceClass(choice) {
  if (runtime.value.eliminatedChoices?.includes(choice)) return 'eliminated'
  if (!runtime.value.locked) return ''
  if (choice === currentQ.value?.correctAnswer) return 'correct'
  if (choice === runtime.value.selectedAnswer) return 'incorrect'
  return 'dimmed'
}

function getProgressClass(index) {
  const res = props.sessionState?.results?.[index]
  const classes = []
  if (index === props.sessionState?.currentIndex) classes.push('current')
  else if (res?.status === 'correct') classes.push('done')
  else if (res?.status === 'incorrect' || res?.status === 'unanswered' || res?.status === 'skipped') classes.push('missed')
  if (props.sessionState?.challengeSchedule?.[index]) classes.push('special')
  return classes
}

function handleKeydown(e) {
  if (status.value === SESSION_STATES.CHALLENGE_INTRO && (e.key === 'Enter' || e.key === ' ')) {
    e.preventDefault()
    handleStartChallenge()
    return
  }
  if (status.value === SESSION_STATES.FEEDBACK && (e.key === 'Enter' || e.key === ' ')) {
    e.preventDefault()
    handleNext()
    return
  }
  if (status.value !== SESSION_STATES.PLAYING || runtime.value.locked) return
  const keyMap = { '1': 0, '2': 1, '3': 2, '4': 3, a: 0, b: 1, c: 2, d: 3 }
  const idx = keyMap[e.key.toLowerCase()]
  if (idx !== undefined && currentQ.value?.choices?.[idx]) {
    selectChoice(currentQ.value.choices[idx])
  }
}

onMounted(() => {
  unsubPlayer = playerManager.subscribe((s) => {
    playerState.value = s
  })
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  unsubPlayer?.()
  playerManager.cleanup()
  props.engine.stopTimer()
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div class="aq-stage-grid">
    <!-- LEFT SIDEBAR -->
    <aside class="aq-col-left">
      <div class="aq-panel">
        <div class="aq-panel-label">SCORE</div>
        <div class="aq-score-num">{{ (sessionState.quizScore || 0).toLocaleString() }}</div>
        <div class="aq-muted">Quiz points</div>
        <div v-if="(sessionState.challengeBonus || 0) > 0" class="aq-challenge-pill">
          ⚡ +{{ sessionState.challengeBonus }} Challenge Bonus
        </div>
      </div>

      <div class="aq-mini-pair">
        <div class="aq-panel">
          <div class="aq-panel-label">STREAK</div>
          <div class="aq-mini-num">{{ sessionState.streak || 0 }}</div>
        </div>
        <div class="aq-panel">
          <div class="aq-panel-label">CORRECT</div>
          <div class="aq-mini-num">{{ sessionState.correctCount || 0 }}/{{ totalAnswered }}</div>
        </div>
      </div>

      <div class="aq-progress-mini-bar">
        <div class="aq-progress-mini-fill" :style="{ width: sessionAccuracy + '%' }"></div>
      </div>

      <div class="aq-panel-label" style="margin-top: 4px;">HINTS</div>

      <button
        type="button"
        class="aq-hint-box aq-hint-btn"
        :disabled="!canUseFiftyFifty"
        @click="engine.useFiftyFiftyHint()"
      >
        <div class="aq-hint-head">
          <strong>50:50</strong>
          <span class="aq-hint-left">{{ sessionState.hintsRemaining?.fiftyFifty || 0 }} left</span>
        </div>
        <small>Remove 2 wrong answers (-35% speed bonus)</small>
      </button>

      <button
        type="button"
        class="aq-hint-box aq-hint-btn"
        :disabled="!canUseLyricsHint"
        @click="engine.useLyricsHint()"
      >
        <div class="aq-hint-head">
          <strong>LYRICS HINT</strong>
          <span class="aq-hint-left">{{ sessionState.hintsRemaining?.lyricsHint || 0 }} left</span>
        </div>
        <small>{{ lyricsDisabledReason }}</small>
      </button>
    </aside>

    <!-- CENTER STAGE: 16:9 VIDEO + EXTERNAL CONTROLS + QUESTION + 2x2 ANSWERS -->
    <main class="aq-col-center">
      <!-- Special Challenge Banner -->
      <div v-if="activeChallenge" class="aq-challenge-banner">
        <div>
          {{ activeChallenge.icon }} <b>SPECIAL ROUND: {{ activeChallenge.name.toUpperCase() }}</b>
          <span class="aq-muted" style="margin-left: 8px;">{{ activeChallenge.description }}</span>
        </div>
        <span class="aq-tag aq-tag-demo">+{{ activeChallenge.bonusPoints }} Bonus</span>
      </div>

      <!-- Top Gameplay Bar -->
      <div class="aq-gameplay-meta-bar">
        <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
          <span class="aq-tag aq-tag-user">Q {{ currentNumber }} / {{ totalQuestions }}</span>
          <span
            v-if="currentQ"
            class="aq-diff-pill"
            :class="'diff-' + currentQ.questionDifficultyLevel.toLowerCase()"
          >
            {{ currentQ.questionDifficultyLevel }} ({{ currentQ.questionDifficulty }})
          </span>
          <span v-if="(playerState.segments?.length || 0) > 1" class="aq-tag aq-tag-demo">
            Segment {{ (playerState.currentSegmentIndex || 0) + 1 }}/{{ playerState.segments.length }}
          </span>
        </div>

        <div style="display: flex; align-items: center; gap: 8px;">
          <span class="aq-countdown-chip" :class="{ urgent: isTimeLow }">
            ⏱ {{ runtime.timeRemaining ?? 0 }}s
          </span>
          <button
            type="button"
            class="aq-btn aq-btn-secondary aq-btn-sm"
            :disabled="status !== SESSION_STATES.PLAYING && status !== SESSION_STATES.PAUSED"
            @click="togglePause"
          >
            {{ status === SESSION_STATES.PAUSED ? '▶ Resume' : '⏸ Pause' }}
          </button>
          <button
            type="button"
            class="aq-btn aq-btn-ghost aq-btn-sm"
            :disabled="status !== SESSION_STATES.PLAYING || runtime.locked"
            @click="handleSkip"
          >
            Skip
          </button>
          <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="$emit('exit-home')">
            Exit
          </button>
        </div>
      </div>

      <!-- 16:9 Video Player (No identifying song/artist metadata leaked before submission) -->
      <div class="aq-video-box">
        <div
          v-show="currentQ?.songSnapshot?.videoSourceType === 'youtube' && playerState.status !== 'error' && playerState.status !== 'unavailable'"
          ref="ytHostRef"
          class="aq-video-media"
        ></div>

        <video
          v-show="currentQ?.songSnapshot?.videoSourceType !== 'youtube' && playerState.status !== 'error' && playerState.status !== 'unavailable'"
          ref="mp4VideoRef"
          class="aq-video-media"
          playsinline
        ></video>

        <!-- Transparent interaction shield while guessing to prevent hover/click YouTube title leakage -->
        <div
          v-if="status === SESSION_STATES.PLAYING && !runtime.locked && playerState.status === 'playing'"
          class="aq-video-hover-shield"
          aria-hidden="true"
        ></div>

        <!-- Special Round Announcement Overlay (Timer does not run until user starts) -->
        <div v-if="status === SESSION_STATES.CHALLENGE_INTRO && activeChallenge" class="aq-video-overlay-state aq-challenge-intro-overlay">
          <span class="aq-tag aq-tag-demo">SPECIAL ROUND</span>
          <div style="font-size: 40px; margin-top: 8px;">{{ activeChallenge.icon }}</div>
          <h3 style="margin: 6px 0 4px; font-size: 24px;">{{ activeChallenge.name.toUpperCase() }}</h3>
          <p v-if="activeChallenge.id === CHALLENGE_TYPES.SPEED_CHALLENGE" class="aq-challenge-spec">
            7 SECONDS · Identify the song before time runs out!
          </p>
          <p v-else class="aq-challenge-spec">
            5 SECONDS AUDIO · Listen carefully! The music will stop before you answer.
          </p>
          <p class="aq-challenge-bonus-note">Challenge Bonus: +{{ activeChallenge.bonusPoints }} pts</p>
          <button type="button" class="aq-btn aq-btn-primary" style="margin-top: 12px;" @click="handleStartChallenge">
            ⚡ Start Challenge
          </button>
        </div>

        <div v-else-if="playerState.status === 'loading'" class="aq-video-overlay-state">
          <div class="aq-spinner"></div>
          <p>Loading video clip...</p>
        </div>

        <div v-else-if="playerState.status === 'transitioning'" class="aq-video-overlay-state">
          <p>Transitioning to next segment...</p>
        </div>

        <div v-else-if="isShortMemoryStopped" class="aq-video-overlay-state">
          <div style="font-size: 32px;">🧠</div>
          <h3 style="margin: 6px 0;">Short Memory Clip Complete</h3>
          <p class="aq-muted">Playback stopped — pick the song from memory with your remaining time!</p>
        </div>

        <div
          v-else-if="playerState.status === 'error' || playerState.status === 'unavailable'"
          class="aq-video-overlay-state"
        >
          <div style="font-size: 28px;">⚠</div>
          <h3 style="margin: 6px 0 4px;">
            {{ playerState.status === 'unavailable' ? 'Video Unavailable' : 'Playback Error' }}
          </h3>
          <p class="aq-muted" style="max-width: 420px; margin-bottom: 12px;">{{ playerState.errorMessage }}</p>
          <div style="display: flex; gap: 8px; flex-wrap: wrap; justify-content: center;">
            <button type="button" class="aq-btn aq-btn-secondary aq-btn-sm" @click="mountCurrentVideo">↻ Retry</button>
            <button type="button" class="aq-btn aq-btn-ghost aq-btn-sm" @click="handleSkip">Skip Question</button>
          </div>
        </div>

        <div v-if="status === SESSION_STATES.PAUSED" class="aq-video-overlay-state">
          <div style="font-size: 32px;">⏸</div>
          <h3 style="margin: 6px 0;">Paused</h3>
          <button type="button" class="aq-btn aq-btn-primary" @click="togglePause">▶ Resume Quiz</button>
        </div>
      </div>

      <!-- External Custom Playback & Volume Controls (outside YouTube iframe) -->
      <div v-if="currentQ" class="aq-external-player-bar">
        <div class="aq-muted" style="font-size: 12px;">
          ▶ {{ playerState.status.toUpperCase() }} ·
          {{ MUSICAL_SECTION_LABELS[playerState.currentSegmentLabel] || playerState.currentSegmentLabel || 'Segment' }}
          ({{ playerState.clipStart }}s–{{ playerState.clipStart + playerState.clipDuration }}s)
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
            aria-label="Playback Volume"
            @input="playerManager.setVolume($event.target.value)"
          />
          <span class="aq-muted" style="font-size: 11px; min-width: 32px;">{{ playerState.muted ? 0 : playerState.volume }}%</span>
          <button
            v-if="status === SESSION_STATES.FEEDBACK || (status === SESSION_STATES.PLAYING && activeChallenge?.id !== CHALLENGE_TYPES.SHORT_MEMORY)"
            type="button"
            class="aq-btn aq-btn-ghost aq-btn-sm"
            @click="playerManager.replaySegment()"
          >
            ↻ Replay
          </button>
        </div>
      </div>

      <div v-if="runtime.lyricsHintRevealed && currentQ?.lyricsHint" class="aq-clue-banner">
        💬 <b>Lyrics Clue:</b> {{ currentQ.lyricsHint }}
      </div>

      <h2 v-if="currentQ" class="aq-question-title">{{ currentQ.prompt }}</h2>

      <div v-if="currentQ" class="aq-choices-2x2">
        <button
          v-for="(choice, idx) in currentQ.choices"
          :key="choice"
          type="button"
          class="aq-choice-tile aq-choice-interactive"
          :class="getChoiceClass(choice)"
          :disabled="status !== SESSION_STATES.PLAYING || runtime.locked || runtime.eliminatedChoices?.includes(choice)"
          @click="selectChoice(choice)"
        >
          <span class="aq-choice-key">{{ ['A', 'B', 'C', 'D'][idx] }}</span>
          <span class="aq-choice-text">{{ choice }}</span>
        </button>
      </div>

      <div v-if="status === SESSION_STATES.FEEDBACK && runtime.outcome" class="aq-feedback-banner" :class="runtime.outcome.status">
        <div>
          <div class="aq-feedback-head">
            <span v-if="runtime.outcome.status === 'correct'">
              ✓ Correct! +{{ runtime.outcome.points.totalPoints }} pts
              <small>
                (Base {{ runtime.outcome.points.basePoints }} + Speed {{ runtime.outcome.points.speedBonus }}<template v-if="runtime.outcome.points.hintPenaltyRatio > 0"> · Hint -{{ Math.round(runtime.outcome.points.hintPenaltyRatio * 100) }}% speed</template>)
              </small>
            </span>
            <span v-else-if="runtime.outcome.status === 'unanswered'">
              ⏱ Time Expired (0 pts) — Correct Answer: {{ runtime.outcome.correctAnswer }}
            </span>
            <span v-else-if="runtime.outcome.status === 'skipped'">
              ⏭ Skipped (0 pts) — Correct Answer: {{ runtime.outcome.correctAnswer }}
            </span>
            <span v-else>
              ✕ Incorrect (0 pts) — Correct Answer: {{ runtime.outcome.correctAnswer }}
            </span>
          </div>
          <p class="aq-muted" style="margin-top: 3px;">
            🎵 <b>{{ runtime.outcome.song.title }}</b>
            <template v-if="runtime.outcome.song.animeTitle"> · {{ runtime.outcome.song.animeTitle }}</template>
            <template v-if="runtime.outcome.song.artist"> · {{ runtime.outcome.song.artist }}</template>
          </p>
          <p v-if="runtime.outcome.challenge" class="aq-muted" style="margin-top: 2px; font-weight: 700;" :style="{ color: runtime.outcome.challenge.passed ? '#fde047' : '#fda4af' }">
            {{ runtime.outcome.challenge.icon }} {{ runtime.outcome.challenge.name }}:
            {{ runtime.outcome.challenge.passed ? `+${runtime.outcome.challenge.awardedBonus} Challenge Bonus!` : 'No Challenge Bonus (Quiz Score preserved)' }}
          </p>
        </div>

        <button type="button" class="aq-btn aq-btn-primary" @click="handleNext">
          {{ currentNumber >= totalQuestions ? 'Finish Session →' : 'Next Question →' }}
        </button>
      </div>
    </main>

    <!-- RIGHT SIDEBAR: PROGRESS + PERSONAL STATS -->
    <aside class="aq-col-right">
      <div class="aq-panel">
        <div style="display: flex; justify-content: space-between; align-items: center;">
          <div class="aq-panel-label">PROGRESS</div>
          <span class="aq-muted" style="font-size: 11px;">{{ currentNumber }}/{{ totalQuestions }}</span>
        </div>
        <div class="aq-progress-grid aq-progress-scroll">
          <div
            v-for="(q, idx) in sessionState.questions"
            :key="q.questionId"
            class="aq-progress-cell"
            :class="getProgressClass(idx)"
          >
            {{ idx + 1 }}<span v-if="sessionState.challengeSchedule?.[idx]" style="font-size: 9px; margin-left: 1px;">⚡</span>
          </div>
        </div>
      </div>

      <div class="aq-panel">
        <div class="aq-panel-label">PERSONAL STATS</div>
        <div class="aq-stat-list">
          <div class="aq-stat-row"><span>Personal Best</span><b>{{ (personalStats?.personalBest?.highestSessionScore || 0).toLocaleString() }}</b></div>
          <div class="aq-stat-row"><span>Best Streak</span><b>{{ Math.max(sessionState.bestStreak || 0, personalStats?.personalBest?.bestStreak || 0) }}</b></div>
          <div class="aq-stat-row"><span>Session Accuracy</span><b>{{ sessionAccuracy }}%</b></div>
          <div class="aq-stat-row"><span>Avg Response</span><b>{{ averageResponseTime }}s</b></div>
          <div class="aq-stat-row"><span>Challenges Passed</span><b>{{ sessionState.challengesPassed || 0 }}/{{ sessionState.challengesTotal || 0 }}</b></div>
        </div>
      </div>
    </aside>
  </div>
</template>
