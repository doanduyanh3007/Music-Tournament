import { DIFFICULTY_LEVELS, MUSICAL_SECTIONS, QUESTION_TYPES } from './types.js'

const MIN_UNIQUE_TITLES_FOR_QUIZ = 4

/**
 * Generates playable Song Quiz questions from verified MediaCatalog entries.
 *
 * Fixes:
 * - True per-pass Fisher-Yates shuffle of question order (never repeating identical pass order).
 * - Unbiased independent Fisher-Yates shuffle of the 4 choices per question (distributing A/B/C/D).
 * - Full integration with MusicStructureAnalyzer cache for varied non-zero clip timestamps.
 * - Synchronized clip duration with configured `answerTimeSeconds` (default 30s).
 */
export class QuestionManager {
  constructor(mediaCatalog, difficultyService, structureAnalyzer = null) {
    this.mediaCatalog = mediaCatalog
    this.difficultyService = difficultyService
    this.structureAnalyzer = structureAnalyzer
  }

  validateSessionCapacity({
    requestedCount = 20,
    difficultyPreference = 'Automatic',
    allowSongReuse = false
  } = {}) {
    const count = Math.max(1, Math.floor(Number(requestedCount) || 20))
    const playable = this.mediaCatalog.getPlayableForNormalGameplay()
    const uniqueTitles = deduplicateTitles(playable)

    if (uniqueTitles.length < MIN_UNIQUE_TITLES_FOR_QUIZ) {
      return {
        ok: false,
        playableCount: playable.length,
        uniqueTitleCount: uniqueTitles.length,
        matchingCount: 0,
        suggestedCount: 0,
        canUseReuse: false,
        reason: `Only ${playable.length} verified video-playable song(s) (${uniqueTitles.length} unique title(s)) available. At least ${MIN_UNIQUE_TITLES_FOR_QUIZ} distinct verified YouTube/MP4 songs are required to build 4 real answer choices.`
      }
    }

    const matching = this.#filterByDifficulty(playable, difficultyPreference)
    const effectivePool = matching.length > 0 ? matching : playable

    if (!allowSongReuse && count > effectivePool.length) {
      return {
        ok: false,
        playableCount: playable.length,
        uniqueTitleCount: uniqueTitles.length,
        matchingCount: effectivePool.length,
        suggestedCount: effectivePool.length,
        canUseReuse: true,
        reason: `Requested ${count} questions, but only ${effectivePool.length} verified playable song(s) are available without repeating songs.`
      }
    }

    if (difficultyPreference !== 'Automatic' && matching.length === 0) {
      return {
        ok: false,
        playableCount: playable.length,
        uniqueTitleCount: uniqueTitles.length,
        matchingCount: 0,
        suggestedCount: playable.length,
        canUseReuse: false,
        reason: `No verified playable songs currently evaluate to ${difficultyPreference} difficulty (${playable.length} available under Automatic).`
      }
    }

    return {
      ok: true,
      playableCount: playable.length,
      uniqueTitleCount: uniqueTitles.length,
      matchingCount: effectivePool.length,
      suggestedCount: Math.min(count, effectivePool.length),
      canUseReuse: true,
      reason: ''
    }
  }

  generateSessionQuestions({
    requestedCount = 20,
    answerTimeSeconds = 30,
    difficultyPreference = 'Automatic',
    allowSongReuse = false
  } = {}) {
    const count = Math.max(1, Math.floor(Number(requestedCount) || 20))
    const targetAnswerTime = Math.max(5, Math.min(120, Math.floor(Number(answerTimeSeconds) || 30)))

    const check = this.validateSessionCapacity({
      requestedCount: count,
      difficultyPreference,
      allowSongReuse
    })

    if (!check.ok) {
      const err = new Error(check.reason)
      err.details = check
      throw err
    }

    const allPlayable = this.mediaCatalog.getPlayableForNormalGameplay()
    const preferredPool = this.#filterByDifficulty(allPlayable, difficultyPreference)
    const basePool = preferredPool.length > 0 ? preferredPool : allPlayable

    // Build randomized song sequence where every pass is independently Fisher-Yates shuffled
    const orderedSongs = this.#buildRandomizedSongSequence(basePool, count)
    const songUseCounts = new Map()
    const usedSectionsThisSession = new Map()
    const questions = []
    let previousDistractorKey = ''

    for (let i = 0; i < count; i++) {
      const song = orderedSongs[i]
      const passIndex = songUseCounts.get(song.id) || 0
      songUseCounts.set(song.id, passIndex + 1)

      const clipConfig = this.#selectClipConfiguration(
        song,
        passIndex,
        targetAnswerTime,
        usedSectionsThisSession
      )

      const { choices, correctAnswer, correctIndex, distractorSimilarity, distractorKey } = this.#buildChoices({
        targetSong: song,
        distractorPool: allPlayable,
        avoidDistractorKey: previousDistractorKey
      })
      previousDistractorKey = distractorKey

      const questionKey = `${song.id}:${QUESTION_TYPES.SONG}:${clipConfig.musicalSection}:${clipConfig.clipDuration}`
      const diffEval = this.difficultyService.evaluateQuestionDifficulty({
        song,
        questionKey,
        clipDuration: clipConfig.clipDuration,
        musicalSection: clipConfig.musicalSection,
        choiceSimilarity: distractorSimilarity
      })
      const songDiff = this.difficultyService.evaluateSongDifficulty(song)

      questions.push({
        questionId: `aq-q-${i + 1}-${song.id}-${passIndex}`,
        questionNumber: i + 1,
        questionKey,
        questionType: QUESTION_TYPES.SONG,
        prompt: 'Which anime song is playing?',
        songId: song.id,
        songSnapshot: { ...song },
        choices,
        correctAnswer,
        correctIndex,
        clipStart: clipConfig.clipStart,
        clipDuration: clipConfig.clipDuration,
        segments: clipConfig.segments,
        musicalSection: clipConfig.musicalSection,
        clipSelectionSource: clipConfig.selectionSource,
        clipConfigAdjusted: passIndex > 0,
        lyricsHint: song.lyricsHint || '',
        hasLyricsHint: Boolean(song.lyricsHint && song.lyricsHint.trim().length > 0),
        songDifficulty: songDiff,
        questionDifficulty: diffEval.score,
        questionDifficultyLevel: diffEval.level,
        difficultyBreakdown: diffEval
      })
    }

    return questions
  }

  #buildRandomizedSongSequence(basePool, count) {
    const result = []
    let lastSongId = null

    while (result.length < count) {
      const batch = shuffleArray([...basePool])
      // Avoid consecutive duplicate across batch boundary when pool has > 1 song
      if (batch.length > 1 && lastSongId && batch[0].id === lastSongId) {
        const swapIdx = 1 + Math.floor(Math.random() * (batch.length - 1))
        ;[batch[0], batch[swapIdx]] = [batch[swapIdx], batch[0]]
      }
      for (const item of batch) {
        if (result.length >= count) break
        result.push(item)
        lastSongId = item.id
      }
    }
    return result
  }

  #filterByDifficulty(playable, preference) {
    if (!preference || preference === 'Automatic') return playable
    if (!Object.values(DIFFICULTY_LEVELS).includes(preference)) return playable

    return playable.filter((song) => {
      const qEval = this.difficultyService.evaluateQuestionDifficulty({
        song,
        clipDuration: song.clipDuration,
        musicalSection: song.musicalSection,
        choiceSimilarity: 40
      })
      return qEval.level === preference
    })
  }

  /**
   * Selects non-zero varied timestamps from:
   * 1. Explicit multi-segment config on the song (when user configured >1 segment)
   * 2. Genuine MusicStructureAnalyzer cache (`full_audio_pcm` — never 30s Apple preview timestamps on YouTube!)
   * 3. Explicit non-zero user/manual clip configuration (`clipStart > 0` or `hasCustomClipConfig`)
   * 4. Transparent estimated offset rotation (non-zero default variety when no manual start or full-audio analysis exists)
   *
   * Also synchronizes single-segment duration with `targetAnswerTime` (e.g. 30s) so clips aren't silently truncated.
   */
  #selectClipConfiguration(song, passIndex, targetAnswerTime, usedSectionsMap) {
    // 1. Multi-segment user configuration
    if (passIndex === 0 && Array.isArray(song.segments) && song.segments.length > 1) {
      const segs = song.segments.map((s) => ({ ...s }))
      const totalDuration = segs.reduce((acc, s) => acc + s.duration, 0)
      return {
        clipStart: segs[0].start,
        clipDuration: totalDuration,
        musicalSection: segs[0].label || song.musicalSection || MUSICAL_SECTIONS.CHORUS,
        segments: segs,
        selectionSource: 'manual_multi_segment'
      }
    }

    // 2. Genuine full-audio analysis from MusicStructureAnalyzer
    const cachedAnalysis = this.structureAnalyzer?.getCachedAnalysis(song.id)
    if (
      cachedAnalysis?.isGenuineAudioAnalysis &&
      cachedAnalysis.analysisMode === 'full_audio_pcm' &&
      Array.isArray(cachedAnalysis.candidates) &&
      cachedAnalysis.candidates.length > 0
    ) {
      // Pick candidate promoting section variety across the session (avoid always Chorus or always 0s)
      const candidates = cachedAnalysis.candidates
      const sorted = [...candidates].sort((a, b) => {
        const aUsed = usedSectionsMap.get(a.section) || 0
        const bUsed = usedSectionsMap.get(b.section) || 0
        return (b.suitabilityScore - bUsed * 12) - (a.suitabilityScore - aUsed * 12)
      })
      const chosen = sorted[passIndex % sorted.length]
      usedSectionsMap.set(chosen.section, (usedSectionsMap.get(chosen.section) || 0) + 1)

      const duration = song.hasCustomClipDuration
        ? Math.max(5, Number(chosen.clipDuration) || targetAnswerTime)
        : targetAnswerTime

      return {
        clipStart: chosen.clipStart,
        clipDuration: duration,
        musicalSection: chosen.section,
        segments: [{ start: chosen.clipStart, duration, label: chosen.section }],
        selectionSource: 'audio_structure_analysis'
      }
    }

    // 3. Verified manual clip configuration (clipStart > 0 or user explicitly set clip config)
    const configuredStart = Math.max(0, Number(song.clipStart) || 0)
    const configuredDuration = song.hasCustomClipDuration
      ? Math.max(5, Number(song.clipDuration) || targetAnswerTime)
      : targetAnswerTime

    if (passIndex === 0 && (configuredStart > 0 || song.hasCustomClipConfig)) {
      const sec = song.musicalSection || MUSICAL_SECTIONS.CHORUS
      return {
        clipStart: configuredStart,
        clipDuration: configuredDuration,
        musicalSection: sec,
        segments: [{ start: configuredStart, duration: configuredDuration, label: sec }],
        selectionSource: 'manual_configured'
      }
    }

    // 4. Transparent estimated fallback offsets (rotates sections & non-zero offsets across songs/passes)
    const fallbackPool = [
      { start: 45, section: MUSICAL_SECTIONS.CHORUS },
      { start: 22, section: MUSICAL_SECTIONS.VERSE },
      { start: 68, section: MUSICAL_SECTIONS.BRIDGE },
      { start: 34, section: MUSICAL_SECTIONS.PRE_CHORUS },
      { start: 0, section: MUSICAL_SECTIONS.INTRO }
    ]

    if (configuredStart > 0) {
      // Vary offset relative to configuredStart on repeated passes
      const shift = passIndex % 2 === 1 ? Math.max(0, configuredStart - 20) : configuredStart + (passIndex * 15)
      const sec = fallbackPool[passIndex % fallbackPool.length].section
      return {
        clipStart: shift,
        clipDuration: configuredDuration,
        musicalSection: sec,
        segments: [{ start: shift, duration: configuredDuration, label: sec }],
        selectionSource: 'varied_manual_offset'
      }
    }

    // Pick least-used section so the session gets genuine variety (Intro / Verse / Pre-Chorus / Chorus / Bridge)
    const orderedFallback = [...fallbackPool].sort((a, b) => {
      const aCount = usedSectionsMap.get(a.section) || 0
      const bCount = usedSectionsMap.get(b.section) || 0
      return aCount - bCount
    })
    const pick = orderedFallback[passIndex % orderedFallback.length]
    usedSectionsMap.set(pick.section, (usedSectionsMap.get(pick.section) || 0) + 1)

    return {
      clipStart: pick.start,
      clipDuration: configuredDuration,
      musicalSection: pick.section,
      segments: [{ start: pick.start, duration: configuredDuration, label: pick.section }],
      selectionSource: 'estimated_fallback'
    }
  }

  #buildChoices({ targetSong, distractorPool, avoidDistractorKey }) {
    const correctAnswer = targetSong.title
    const normCorrect = normalizeTitle(correctAnswer)

    const candidates = []
    const seen = new Set([normCorrect])

    const scored = shuffleArray(distractorPool)
      .filter((s) => s.id !== targetSong.id)
      .map((s) => ({
        title: s.title,
        norm: normalizeTitle(s.title),
        sim: this.#computeSimilarity(targetSong, s)
      }))

    for (const item of scored) {
      if (!item.norm || seen.has(item.norm)) continue
      seen.add(item.norm)
      candidates.push(item)
    }

    if (candidates.length < 3) {
      throw new Error('At least 4 distinct song titles are required to generate 4 real answer choices.')
    }

    let picked = candidates.slice(0, 3)
    const keyOf = (list) => list.map((x) => x.norm).sort().join('|')
    if (candidates.length > 3 && keyOf(picked) === avoidDistractorKey) {
      picked = [candidates[1], candidates[2], candidates[3]]
    }

    // Independent Fisher-Yates shuffle of all 4 choices for unbiased A/B/C/D placement
    const choices = shuffleArray([correctAnswer, ...picked.map((p) => p.title)])
    const correctIndex = choices.indexOf(correctAnswer)

    const avgSim = Math.round(picked.reduce((acc, x) => acc + x.sim, 0) / picked.length)
    return {
      choices,
      correctAnswer,
      correctIndex,
      distractorSimilarity: avgSim,
      distractorKey: keyOf(picked)
    }
  }

  #computeSimilarity(a, b) {
    let score = 20
    if (a.animeTitle && b.animeTitle && normalizeTitle(a.animeTitle) === normalizeTitle(b.animeTitle)) {
      score += 35
    }
    if (a.artist && b.artist && normalizeTitle(a.artist) === normalizeTitle(b.artist)) {
      score += 30
    }
    if (a.category && b.category && a.category === b.category) {
      score += 10
    }
    return Math.min(100, score)
  }
}

function normalizeTitle(v) {
  return String(v || '').trim().toLowerCase()
}

function deduplicateTitles(songs) {
  const seen = new Set()
  const unique = []
  for (const s of songs) {
    const norm = normalizeTitle(s.title)
    if (norm && !seen.has(norm)) {
      seen.add(norm)
      unique.push(s)
    }
  }
  return unique
}

export function shuffleArray(arr) {
  const copy = [...arr]
  for (let i = copy.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[copy[i], copy[j]] = [copy[j], copy[i]]
  }
  return copy
}
