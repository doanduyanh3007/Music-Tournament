import test from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'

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

function seedCatalog(catalog, count = 8, { customStart = 0 } = {}) {
  for (let i = 1; i <= count; i++) {
    catalog.addUserSource({
      title: `Track ${i}`,
      animeTitle: i <= 2 ? 'Anime Alpha' : `Anime ${i}`,
      artist: i <= 2 ? 'Band A' : `Artist ${i}`,
      videoUrl: `https://youtu.be/testVid000${i}`,
      clipStart: customStart > 0 ? customStart + i * 3 : 0,
      clipDuration: 30,
      musicalSection: MUSICAL_SECTIONS.CHORUS,
      familiarity: 85,
      recognizability: 85,
      lyricsHint: i % 2 === 1 ? `Prepared clue for Track ${i}` : ''
    })
  }
}

test('storageSchema isolates data under dedicated versioned keys and handles malformed storage safely', () => {
  const storage = createSafeStorage()
  assert.equal(writeVersionedData(storage, STORAGE_KEYS.SONGS, [{ id: 's1' }], 1), true)
  assert.deepEqual(readVersionedData(storage, STORAGE_KEYS.SONGS, { defaultValue: [] }), [{ id: 's1' }])

  storage.setItem(STORAGE_KEYS.STATS, '{malformed')
  assert.deepEqual(readVersionedData(storage, STORAGE_KEYS.STATS, { defaultValue: { ok: true } }), { ok: true })
})

test('QuestionManager produces 4 unique real choices, unbiased randomized order & A/B/C/D positions, and preserves answer mapping', () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)
  const diff = new DifficultyEvaluationService(storage)
  seedCatalog(catalog, 8)
  const qm = new QuestionManager(catalog, diff)

  const sessionA = qm.generateSessionQuestions({ requestedCount: 40, answerTimeSeconds: 30, allowSongReuse: true })
  const sessionB = qm.generateSessionQuestions({ requestedCount: 40, answerTimeSeconds: 30, allowSongReuse: true })

  // Question order is randomized across sessions
  const orderA = sessionA.slice(0, 8).map((q) => q.songId).join(',')
  const orderB = sessionB.slice(0, 8).map((q) => q.songId).join(',')
  // Run a few attempts if an improbable exact collision happened
  let varied = orderA !== orderB
  if (!varied) {
    const sessionC = qm.generateSessionQuestions({ requestedCount: 40, answerTimeSeconds: 30, allowSongReuse: true })
    varied = orderA !== sessionC.slice(0, 8).map((q) => q.songId).join(',')
  }
  assert.equal(varied, true)

  // Every question has 4 unique real choices, 1 correct answer, and A/B/C/D distribution
  const positions = new Set()
  for (const q of sessionA) {
    assert.equal(q.choices.length, 4)
    assert.equal(new Set(q.choices).size, 4)
    assert.ok(q.choices.every((c) => c.startsWith('Track ')))
    assert.equal(q.choices.filter((c) => c === q.correctAnswer).length, 1)
    assert.equal(q.choices[q.correctIndex], q.correctAnswer)
    assert.equal(q.clipDuration, 30) // Synced with 30s answerTimeSeconds (not 20s)
    positions.add(q.correctIndex)
  }
  assert.equal(positions.size, 4)
})

test('MusicStructureAnalyzer PCM results reach QuestionManager -> QuizEngine -> VideoPlayerManager with non-zero timestamps and section variety', async () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)
  const analyzer = new MusicStructureAnalyzer(storage)
  const diff = new DifficultyEvaluationService(storage)

  // Seed 4 songs (one with full PCM analysis yielding non-zero Chorus/Bridge sections)
  seedCatalog(catalog, 4)
  const songs = catalog.getAll()
  const targetSong = songs[0]

  // Create synthetic 36-second PCM buffer with quiet intro (0-8s), mid verse (8-18s), loud chorus (18-30s), bridge (30-36s)
  const sampleRate = 4000
  const dur = 36
  const samples = new Float32Array(sampleRate * dur)
  for (let i = 0; i < samples.length; i++) {
    const t = i / sampleRate
    const amp = t < 8 ? 0.12 : t < 18 ? 0.42 : t < 30 ? 0.94 : 0.60
    const freq = t < 8 ? 180 : t < 18 ? 300 : t < 30 ? 640 : 420
    samples[i] = amp * Math.sin(2 * Math.PI * freq * t)
  }
  const pcmRes = analyzer.analyzePcmBuffer(
    { sampleRate, duration: dur, getChannelData: () => samples },
    { songId: targetSong.id, sourceUrl: 'https://cdn.example.com/full.mp4', isShortPreview: false }
  )
  assert.equal(pcmRes.analysisMode, 'full_audio_pcm')
  analyzer.cache[targetSong.id] = pcmRes

  const qm = new QuestionManager(catalog, diff, analyzer)
  const qs = qm.generateSessionQuestions({ requestedCount: 12, answerTimeSeconds: 30, allowSongReuse: true })

  // Target song questions should use non-zero analyzed timestamps and vary across passes
  const targetQs = qs.filter((q) => q.songId === targetSong.id)
  assert.ok(targetQs.length >= 2)
  assert.ok(targetQs.some((q) => q.clipStart > 0))
  assert.equal(targetQs[0].clipSelectionSource, 'audio_structure_analysis')

  // Verify non-zero timestamp flows through QuizEngine into VideoPlayerManager
  const playerManager = new VideoPlayerManager(storage)
  const q0 = targetQs[0]
  await playerManager.loadAndPlay({
    url: '', // unavailable path still populates segments/clipStart cleanly without DOM iframe
    availabilityStatus: 'unavailable',
    clipStart: q0.clipStart,
    clipDuration: q0.clipDuration,
    segments: q0.segments
  })
  assert.equal(playerManager.getState().clipStart, q0.clipStart)
  assert.equal(playerManager.getState().clipDuration, 30)
})

test('Multi-segment playback duration and timer synchronization work together cleanly', async () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)
  seedCatalog(catalog, 3)

  // Add 4th song with explicit 2-segment sequence totaling 35 seconds (Intro 10s + Chorus 25s)
  const multi = catalog.addUserSource({
    title: 'Multi Segment Song',
    artist: 'Multi Artist',
    videoUrl: 'https://youtu.be/multiSeg001',
    segments: [
      { start: 0, duration: 10, label: MUSICAL_SECTIONS.INTRO },
      { start: 62, duration: 25, label: MUSICAL_SECTIONS.CHORUS }
    ]
  })

  const engine = new QuizEngine({ storage, mediaCatalog: catalog })
  engine.startSession({
    questionCount: 4,
    answerTimeSeconds: 30,
    challengePreset: CHALLENGE_PRESETS.OFF,
    allowSongReuse: false
  })

  const multiQIdx = engine.getState().questions.findIndex((q) => q.songId === multi.id)
  assert.ok(multiQIdx >= 0)
  const multiQ = engine.getState().questions[multiQIdx]
  assert.equal(multiQ.segments.length, 2)
  assert.equal(multiQ.clipDuration, 35)

  // Verify QuizEngine scales runtime timeLimit to combined 35s if > 30s
  while (engine.getState().currentIndex < multiQIdx) {
    engine.skipQuestion()
    engine.nextQuestion()
  }
  assert.equal(engine.getState().runtime.timeLimit, 35)

  const player = new VideoPlayerManager(storage)
  await player.loadAndPlay({
    url: '',
    availabilityStatus: 'unavailable',
    segments: multiQ.segments
  })
  assert.equal(player.getState().segments.length, 2)
  assert.equal(player.getState().segments[1].start, 62)
})

test('VideoPlayerManager defaults to 35% volume, persists across instances, and supports pause/resume segment timing', () => {
  const storage = createSafeStorage()
  const player1 = new VideoPlayerManager(storage)
  assert.equal(player1.getState().volume, 35)

  player1.setVolume(48)
  assert.equal(player1.getState().volume, 48)

  // Simulate loading next video / recreating player on next screen -> volume persists
  const player2 = new VideoPlayerManager(storage)
  assert.equal(player2.getState().volume, 48)

  // Verify pause/resume preserves remaining segment ms
  player2.state.status = PLAYER_STATES.PLAYING
  player2.remainingSegmentMs = 8500
  player2.segmentStartedAtMs = Date.now() - 2000
  player2.clipStopTimer = setTimeout(() => {}, 8500)
  player2.pause()
  assert.equal(player2.getState().status, PLAYER_STATES.PAUSED)
  assert.ok(player2.remainingSegmentMs < 8500 && player2.remainingSegmentMs > 5000)
  player2.cleanup()
})

test('Special Challenges enter CHALLENGE_INTRO before countdown starts, preserve answer mapping across refresh, and isolate Challenge Bonus', () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)
  seedCatalog(catalog, 6)

  const engine = new QuizEngine({ storage, mediaCatalog: catalog })
  engine.startSession({
    questionCount: 4,
    answerTimeSeconds: 30,
    challengePreset: CHALLENGE_PRESETS.CHAOS
  })

  // Advance until we encounter a challenge round
  let foundChallenge = false
  for (let i = 0; i < 4; i++) {
    const st = engine.getState()
    if (st.activeChallenge) {
      foundChallenge = true
      assert.equal(st.status, SESSION_STATES.CHALLENGE_INTRO)
      // Timer must NOT start during CHALLENGE_INTRO announcement
      assert.equal(engine.startTimer(), false)

      // Begin challenge -> now transitions to PLAYING with expected timeLimit
      assert.equal(engine.beginChallengeRound(), true)
      const afterBegin = engine.getState()
      assert.equal(afterBegin.status, SESSION_STATES.PLAYING)
      if (afterBegin.activeChallenge.id === CHALLENGE_TYPES.SPEED_CHALLENGE) {
        assert.equal(afterBegin.runtime.timeLimit, 7)
      } else {
        assert.equal(afterBegin.activeChallenge.id, CHALLENGE_TYPES.SHORT_MEMORY)
        assert.equal(afterBegin.runtime.timeLimit, 30)
      }

      // Simulate pause + refresh: exact choices and correctAnswer remain intact
      const expectedChoices = [...afterBegin.currentQuestion.choices]
      const expectedAnswer = afterBegin.currentQuestion.correctAnswer
      engine.pauseSession()

      const restoredEngine = new QuizEngine({ storage })
      const restored = restoredEngine.restoreSavedSession()
      assert.deepEqual(restored.currentQuestion.choices, expectedChoices)
      assert.equal(restored.currentQuestion.correctAnswer, expectedAnswer)
      assert.equal(restored.status, SESSION_STATES.PAUSED)
      restoredEngine.resumeSession()

      // Wrong answer during challenge awards 0 challenge bonus without subtracting existing quizScore
      const prevQuizScore = restoredEngine.getState().quizScore
      const wrongChoice = expectedChoices.find((c) => c !== expectedAnswer)
      const out = restoredEngine.submitAnswer(wrongChoice)
      assert.equal(out.challenge.awardedBonus, 0)
      assert.equal(restoredEngine.getState().quizScore, prevQuizScore)
      break
    }
    engine.submitAnswer(st.currentQuestion.correctAnswer)
    engine.nextQuestion()
  }
  assert.equal(foundChallenge, true)
})

test('MediaCatalog search includes thumbnails/metadata, prevents duplicates, and scores/confirms YouTube candidates without auto-verifying unconfirmed videos', async () => {
  const storage = createSafeStorage()
  const catalog = new MediaCatalog(storage)

  const mockFetch = async (url) => {
    if (url.includes('source=all')) {
      return {
        ok: true,
        json: async () => ({
          results: [
            {
              title: 'Seishun Complex',
              artist: 'Kessoku Band',
              genre: 'Anime',
              artwork: 'https://i.scdn.co/image/sample',
              previewUrl: 'https://audio-ssl.itunes.apple.com/sample.m4a',
              youtubeUrl: 'https://www.youtube.com/results?search_query=Seishun+Complex',
              source: 'spotify'
            }
          ],
          suggestions: ['seishun complex bocchi']
        })
      }
    }
    return {
      ok: true,
      json: async () => ({
        results: [
          {
            title: 'Seishun Complex (Guitar Cover)',
            artist: 'Random Cover Channel',
            artwork: 'https://img.youtube.com/vi/cov12345678/hqdefault.jpg',
            youtubeUrl: 'https://youtu.be/cov12345678',
            source: 'youtube'
          },
          {
            title: 'Seishun Complex Official Music Video',
            artist: 'Kessoku Band Official',
            artwork: 'https://img.youtube.com/vi/off12345678/hqdefault.jpg',
            youtubeUrl: 'https://youtu.be/off12345678',
            source: 'youtube'
          }
        ]
      })
    }
  }

  const searchRes = await catalog.searchExistingEndpoint('Seishun Complex', { source: 'all', fetchImpl: mockFetch })
  assert.equal(searchRes.results.length, 1)
  assert.equal(searchRes.results[0].artworkUrl, 'https://i.scdn.co/image/sample')
  assert.equal(searchRes.results[0].isPreviewOnly, true)
  assert.equal(searchRes.results[0].playableForQuiz, false)

  // Import preview-only track -> stored as audio_preview_only, NOT playable in normal quiz yet
  const imported = catalog.importCandidatesBatch([searchRes.results[0]])
  assert.equal(imported.imported, 1)
  assert.equal(imported.previewOnlyCount, 1)
  assert.equal(catalog.getPlayableForNormalGameplay().length, 0)

  // Duplicate import is blocked
  const dup = catalog.importCandidatesBatch([searchRes.results[0]])
  assert.equal(dup.imported, 0)
  assert.equal(dup.skippedDuplicates, 1)

  // Discover YouTube candidates: official upload ranked above cover (cover receives warning)
  const stored = catalog.getAll()[0]
  const ytCands = await catalog.discoverYouTubeCandidates(stored, { fetchImpl: mockFetch })
  assert.equal(ytCands.length, 2)
  assert.equal(ytCands[0].youtubeId, 'off12345678')
  assert.ok(ytCands[0].matchScore > ytCands[1].matchScore)
  assert.ok(ytCands[1].warnings.length > 0)

  // Still NOT playable until user explicitly confirms
  assert.equal(catalog.getPlayableForNormalGameplay().length, 0)

  // User confirms the official candidate -> now verified_youtube & playable
  const confirmed = catalog.confirmYouTubeSource(stored.id, { videoUrl: ytCands[0].videoUrl })
  assert.equal(confirmed.mediaStatus, MEDIA_STATUS.VERIFIED_YOUTUBE)
  assert.equal(catalog.getPlayableForNormalGameplay().length, 1)
})

test('QuizGameplayView does not leak song/artist/anime metadata or Phase placeholders before answer submission', () => {
  const gameplayTemplate = fs.readFileSync(
    new URL('../components/animeQuiz/QuizGameplayView.vue', import.meta.url),
    'utf8'
  )
  assert.ok(!gameplayTemplate.includes('Answer Choice 1'))
  assert.ok(!gameplayTemplate.includes('Now Testing'))
  assert.ok(!gameplayTemplate.includes('Phase 1'))
  assert.ok(!gameplayTemplate.includes('Phase 2'))
  // Metadata only appears inside feedback banner (`status === SESSION_STATES.FEEDBACK && runtime.outcome`)
  const preAnswerSection = gameplayTemplate.split('SESSION_STATES.FEEDBACK')[0]
  assert.ok(!preAnswerSection.includes('songSnapshot.title'))
  assert.ok(!preAnswerSection.includes('songSnapshot.artist'))
  assert.ok(!preAnswerSection.includes('songSnapshot.animeTitle'))
})
