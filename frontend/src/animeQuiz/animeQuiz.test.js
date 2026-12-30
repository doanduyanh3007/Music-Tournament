import test from 'node:test'
import assert from 'node:assert/strict'

import {
  BASE_POINTS_BY_DIFFICULTY,
  CHALLENGE_PRESETS,
  CHALLENGE_TYPES,
  DIFFICULTY_LEVELS,
  MEDIA_STATUS,
  MUSICAL_SECTIONS,
  PLAYER_STATES,
  RECORD_ORIGINS,
  STORAGE_KEYS,
  VIDEO_SOURCE_TYPES
} from './types.js'
import { createSafeStorage, readVersionedData, writeVersionedData } from './storageSchema.js'
import { VideoPlayerManager, extractYouTubeId, inferVideoSourceType } from './VideoPlayerManager.js'
import { MediaCatalog } from './mediaCatalog.js'
import { DifficultyEvaluationService } from './DifficultyEvaluationService.js'
import { MusicStructureAnalyzer } from './MusicStructureAnalyzer.js'
import { ChallengeScheduler } from './ChallengeScheduler.js'
import { PersistenceService } from './PersistenceService.js'
import { QuestionManager } from './QuestionManager.js'
import { QuizEngine, SESSION_STATES } from './QuizEngine.js'

function seedCatalog(catalog, count = 6) {
  for (let i = 1; i <= count; i++) {
    catalog.addUserSource({
      title: `Track ${i}`,
      animeTitle: i <= 2 ? 'Anime Alpha' : `Anime ${i}`,
      artist: i <= 2 ? 'Band A' : `Artist ${i}`,
      videoUrl: `https://youtu.be/testVid000${i}`,
      clipStart: 10 + i * 2,
      clipDuration: 20,
      musicalSection: MUSICAL_SECTIONS.CHORUS,
      familiarity: 85,
      recognizability: 85,
      lyricsHint: i % 2 === 1 ? `Prepared clue for Track ${i}` : ''
    })
  }
}

test('storageSchema isolates data under dedicated versioned keys and handles malformed storage safely', () => {
  const storage = createSafeStorage()
  const ok = writeVersionedData(storage, STORAGE_KEYS.SONGS, [{ id: 's1' }], 1)
  assert.equal(ok, true)
  assert.deepEqual(readVersionedData(storage, STORAGE_KEYS.SONGS, { defaultValue: [] }), [{ id: 's1' }])

  storage.setItem(STORAGE_KEYS.STATS, '{not-valid-json')
  assert.deepEqual(readVersionedData(storage, STORAGE_KEYS.STATS, { defaultValue: { ok: true } }), { ok: true })
})

test('MediaCatalog syncs existing Quiz Library & Tournaments, excludes preview-only records from video gameplay, and prevents duplicates', async () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)

  catalog.addUserSource({
    title: 'Existing User Song',
    artist: 'User Band',
    videoUrl: 'https://www.youtube.com/watch?v=abcdefghijk'
  })

  const mockFetch = async (url, init) => {
    assert.equal(init.method, 'GET')
    if (url.startsWith('/api/quiz/songs')) {
      return {
        ok: true,
        json: async () => ({
          content: [
            { id: 10, title: 'Lib YouTube Song', artist: 'Artist A', genre: 'Anime', youtubeUrl: 'https://www.youtube.com/watch?v=12345678901', popularityScore: 80 },
            { id: 11, title: 'Preview Only Track', artist: 'Artist B', genre: 'J-Pop', youtubeUrl: '', previewUrl: 'https://audio-ssl.itunes.apple.com/preview.m4a' },
            { id: 12, title: 'Duplicate URL Song', artist: 'Artist X', youtubeUrl: 'https://youtu.be/abcdefghijk' }
          ]
        })
      }
    }
    if (url === '/api/tournaments') {
      return { ok: true, json: async () => [{ id: 1, name: 'Anisong Cup' }] }
    }
    if (url === '/api/tournaments/1') {
      return {
        ok: true,
        json: async () => ({
          id: 1,
          name: 'Anisong Cup',
          songs: [
            { id: 99, title: 'Tournament Track', artist: 'Band T', link: 'https://www.youtube.com/watch?v=99887766554' },
            { id: 100, title: 'Spotify Only Tournament Track', artist: 'Band S', link: 'https://open.spotify.com/track/abc123' }
          ]
        })
      }
    }
    return { ok: false, status: 404 }
  }

  const syncRes = await catalog.syncFromExistingLibrary({ fetchImpl: mockFetch })
  assert.equal(syncRes.imported, 4)
  assert.equal(syncRes.skippedDuplicates, 1)
  assert.equal(syncRes.previewOnlyCount, 1)
  assert.equal(syncRes.needsConfigCount, 1)

  const all = catalog.getAll()
  const previewOnly = all.find((r) => r.title === 'Preview Only Track')
  assert.equal(previewOnly.mediaStatus, MEDIA_STATUS.AUDIO_PREVIEW_ONLY)
  assert.equal(previewOnly.recordOrigin, RECORD_ORIGINS.IMPORTED_QUIZ)

  // Audio-preview-only and Spotify-only tracks are NOT treated as playable YouTube video rounds
  const playable = catalog.getPlayableForNormalGameplay()
  assert.equal(playable.length, 3)
  assert.ok(playable.every((r) => r.videoUrl && r.videoSourceType === VIDEO_SOURCE_TYPES.YOUTUBE))
})

test('MusicStructureAnalyzer separates Musical Structure vs Quiz Suitability on PCM audio and falls back honestly for YouTube-only songs', async () => {
  const storage = createSafeStorage()
  const analyzer = new MusicStructureAnalyzer(storage)

  // 1. Synthetic 18-second PCM audio with quiet intro, mid verse, loud bright chorus
  const sampleRate = 8000
  const durationSec = 18
  const samples = new Float32Array(sampleRate * durationSec)
  for (let i = 0; i < samples.length; i++) {
    const t = i / sampleRate
    const amp = t < 5 ? 0.15 : t < 11 ? 0.45 : 0.92
    const freq = t < 5 ? 220 : t < 11 ? 330 : 660
    samples[i] = amp * Math.sin(2 * Math.PI * freq * t)
  }
  const fakeBuffer = {
    sampleRate,
    duration: durationSec,
    getChannelData: () => samples
  }

  const pcmResult = analyzer.analyzePcmBuffer(fakeBuffer, { songId: 'pcm-1', sourceUrl: 'https://cdn.example.com/song.mp4' })
  assert.equal(pcmResult.isGenuineAudioAnalysis, true)
  assert.ok(pcmResult.segments.length >= 2)
  assert.ok(pcmResult.candidates.length >= 1)
  assert.ok('structure' in pcmResult.segments[0])
  assert.ok('suitability' in pcmResult.segments[0])
  assert.ok(pcmResult.segments[0].suitability.score >= 0 && pcmResult.segments[0].suitability.score <= 100)

  // 2. YouTube-only song without CORS audio stream uses honest estimated/manual fallback
  const ytFallback = await analyzer.analyzeSong({
    id: 'yt-1',
    videoUrl: 'https://youtu.be/dQw4w9WgXcQ',
    videoSourceType: VIDEO_SOURCE_TYPES.YOUTUBE,
    clipStart: 42,
    clipDuration: 18
  })
  assert.equal(ytFallback.isGenuineAudioAnalysis, false)
  assert.equal(ytFallback.analysisMode, 'estimated_manual_fallback')
  assert.equal(ytFallback.candidates[0].clipStart, 42)
  assert.ok(analyzer.getCachedAnalysis('yt-1'))
})

test('VideoPlayerManager supports multi-segment metadata, YouTube/MP4 inference, unavailable/error states, and cleanup', async () => {
  assert.equal(extractYouTubeId('https://youtu.be/dQw4w9WgXcQ'), 'dQw4w9WgXcQ')
  assert.equal(inferVideoSourceType('https://cdn.example.com/clip.mp4?token=1'), VIDEO_SOURCE_TYPES.MP4)
  assert.equal(inferVideoSourceType('https://www.youtube.com/watch?v=dQw4w9WgXcQ'), VIDEO_SOURCE_TYPES.YOUTUBE)

  const manager = new VideoPlayerManager()
  await manager.loadAndPlay({
    url: '',
    availabilityStatus: 'unavailable',
    segments: [
      { start: 0, duration: 6, label: 'INTRO' },
      { start: 60, duration: 10, label: 'CHORUS' }
    ]
  })
  assert.equal(manager.getState().status, PLAYER_STATES.UNAVAILABLE)
  assert.equal(manager.getState().segments.length, 2)

  await manager.loadAndPlay({ url: 'https://example.com/invalid' })
  assert.equal(manager.getState().status, PLAYER_STATES.ERROR)

  const meta = manager.preloadNextMetadata({
    id: 'next-1',
    videoUrl: 'https://www.youtube.com/watch?v=dQw4w9WgXcQ',
    segments: [{ start: 0, duration: 5 }, { start: 50, duration: 10 }]
  })
  assert.equal(meta.segmentCount, 2)
  manager.cleanup()
  assert.equal(manager.getState().status, PLAYER_STATES.IDLE)
})

test('DifficultyEvaluationService classifies thresholds, redistributes missing history weights, and separates Global vs Personal', () => {
  const storage = createSafeStorage()
  const svc = new DifficultyEvaluationService(storage, { minSampleThreshold: 5 })

  assert.equal(svc.classifyScore(34), DIFFICULTY_LEVELS.EASY)
  assert.equal(svc.classifyScore(35), DIFFICULTY_LEVELS.NORMAL)
  assert.equal(svc.classifyScore(69), DIFFICULTY_LEVELS.NORMAL)
  assert.equal(svc.classifyScore(70), DIFFICULTY_LEVELS.HARD)

  const weights = svc.getRedistributedWeights()
  assert.equal(weights.historicalPerformance, 0)
  assert.ok(Math.abs(weights.clipDuration + weights.musicalSection + weights.songFamiliarity + weights.choiceSimilarity - 1) < 1e-9)

  svc.recordOutcome({ songId: 's1', questionKey: 'qk', correct: false, responseTime: 28, hintsUsed: 1, scope: 'personal' })
  svc.recordOutcome({ songId: 's1', questionKey: 'qk', correct: false, responseTime: 29, hintsUsed: 1, scope: 'personal' })
  const res = svc.evaluateQuestionDifficulty({ song: { id: 's1', familiarity: 85, recognizability: 85 }, questionKey: 'qk', clipDuration: 20, musicalSection: MUSICAL_SECTIONS.CHORUS })
  assert.equal(res.globalDifficulty.hasHistory, false)
  assert.equal(res.personalDifficulty.isPersonalized, true)
})

test('ChallengeScheduler schedules Speed & Short Memory without back-to-back repeats and keeps Challenge Bonus separate from Quiz Score', () => {
  const scheduler = new ChallengeScheduler()
  const map20 = scheduler.schedule(20, CHALLENGE_PRESETS.NORMAL)
  const entries = Object.entries(map20).map(([idx, ch]) => ({ idx: Number(idx), ch }))
  assert.equal(entries.length, 2)
  assert.ok(entries.every((e) => e.ch.id === CHALLENGE_TYPES.SPEED_CHALLENGE || e.ch.id === CHALLENGE_TYPES.SHORT_MEMORY))
  assert.notEqual(entries[0].ch.id, entries[1].ch.id)

  const failChallenge = ChallengeScheduler.scoreChallenge({ challenge: entries[0].ch, isCorrect: false })
  assert.equal(failChallenge.awardedBonus, 0)
  assert.equal(failChallenge.passed, false)
})

test('QuizEngine MVP end-to-end: 20/50/100/custom generation, scoring, hints, challenges, refresh persistence, and Personal Best', () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)
  seedCatalog(catalog, 6)

  const engine = new QuizEngine({ storage, mediaCatalog: catalog })

  // Capacity checks (20/50/100 with reuse enabled; <4 songs rejected)
  const q20 = engine.questionManager.generateSessionQuestions({ requestedCount: 20, allowSongReuse: true })
  const q50 = engine.questionManager.generateSessionQuestions({ requestedCount: 50, allowSongReuse: true })
  const q100 = engine.questionManager.generateSessionQuestions({ requestedCount: 100, allowSongReuse: true })
  assert.equal(q20.length, 20)
  assert.equal(q50.length, 50)
  assert.equal(q100.length, 100)

  // Start a 4-question session with Chaos challenges so both quiz and challenge logic run
  engine.startSession({
    questionCount: 4,
    answerTimeSeconds: 30,
    challengePreset: CHALLENGE_PRESETS.CHAOS,
    allowSongReuse: false
  })

  // Answer Q1 correctly using 50:50
  const q1 = engine.getState().currentQuestion
  assert.equal(engine.useFiftyFiftyHint(), true)
  const out1 = engine.submitAnswer(q1.correctAnswer)
  assert.equal(out1.status, 'correct')
  assert.ok(out1.points.basePoints >= BASE_POINTS_BY_DIFFICULTY[DIFFICULTY_LEVELS.EASY])
  assert.equal(engine.submitAnswer(q1.correctAnswer), null)

  // Advance to Q2, then simulate browser refresh by restoring with a fresh QuizEngine instance
  engine.nextQuestion()
  const restoredEngine = new QuizEngine({ storage })
  const restored = restoredEngine.restoreSavedSession()
  assert.ok(restored)
  assert.equal(restored.currentIndex, 1)
  assert.equal(restored.correctCount, 1)

  // Complete remaining 3 questions (Q2 wrong, Q3 timeout, Q4 correct)
  const q2 = restoredEngine.getState().currentQuestion
  restoredEngine.submitAnswer(q2.choices.find((c) => c !== q2.correctAnswer))
  restoredEngine.nextQuestion()
  restoredEngine.handleTimeout()
  restoredEngine.nextQuestion()
  const q4 = restoredEngine.getState().currentQuestion
  restoredEngine.submitAnswer(q4.correctAnswer)
  const summary = restoredEngine.nextQuestion()

  assert.equal(restoredEngine.getState().status, SESSION_STATES.COMPLETED)
  assert.equal(summary.correctCount, 2)
  assert.equal(summary.incorrectCount, 1)
  assert.equal(summary.unansweredCount, 1)
  assert.equal(summary.incorrectQuestions.length, 2)
  assert.equal(restoredEngine.hasSavedSession(), false)

  // Verify Personal Best & lifetime stats persisted
  const statsSvc = new PersistenceService(storage)
  const stats = statsSvc.getStatsSummary()
  assert.equal(stats.lifetime.sessionsCompleted, 1)
  assert.equal(stats.lifetime.totalCorrect, 2)
  assert.ok(stats.personalBest.highestSessionScore >= summary.quizScore)
  assert.equal(stats.recentSessions[0].incorrectQuestions.length, 2)
})
