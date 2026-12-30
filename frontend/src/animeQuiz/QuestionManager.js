import { DIFFICULTY_LEVELS, MUSICAL_SECTIONS, QUESTION_TYPES } from './types.js'

const MIN_UNIQUE_TITLES_FOR_QUIZ = 4

/**
 * Generates playable Song Quiz questions from verified MediaCatalog entries.
 * - Uses cached MusicStructureAnalyzer candidates & multi-segment sequences when available.
 * - Never fabricates songs or placeholder answer choices.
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
    difficultyPreference = 'Automatic',
    allowSongReuse = false
  } = {}) {
    const count = Math.max(1, Math.floor(Number(requestedCount) || 20))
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
    const sourcePool = shuffleArray(preferredPool.length > 0 ? preferredPool : allPlayable)

    const questions = []
    let previousDistractorKey = ''
    let positionCycle = shuffleArray([0, 1, 2, 3])

    for (let i = 0; i < count; i++) {
      const song = sourcePool[i % sourcePool.length]
      const passIndex = Math.floor(i / sourcePool.length)
      const clipConfig = this.#selectClipConfiguration(song, passIndex)

      if (i > 0 && i % 4 === 0) {
        positionCycle = shuffleArray([0, 1, 2, 3])
      }
      const targetPos = positionCycle[i % 4]

      const { choices, correctAnswer, distractorSimilarity, distractorKey } = this.#buildChoices({
        targetSong: song,
        distractorPool: allPlayable,
        targetPosition: targetPos,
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
        correctIndex: targetPos,
        clipStart: clipConfig.clipStart,
        clipDuration: clipConfig.clipDuration,
        segments: clipConfig.segments,
        musicalSection: clipConfig.musicalSection,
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

  #selectClipConfiguration(song, passIndex) {
    // 1. If user explicitly configured multiple segments on this song, honor them on pass 0
    if (passIndex === 0 && Array.isArray(song.segments) && song.segments.length > 1) {
      const totalDuration = song.segments.reduce((acc, s) => acc + s.duration, 0)
      return {
        clipStart: song.segments[0].start,
        clipDuration: totalDuration,
        musicalSection: song.segments[0].label || song.musicalSection || MUSICAL_SECTIONS.CHORUS,
        segments: song.segments.map((s) => ({ ...s }))
      }
    }

    // 2. If genuine audio analysis exists with multiple candidate segments, vary by passIndex
    const cachedAnalysis = this.structureAnalyzer?.getCachedAnalysis(song.id)
    if (cachedAnalysis?.isGenuineAudioAnalysis && Array.isArray(cachedAnalysis.candidates) && cachedAnalysis.candidates.length > 0) {
      const cand = cachedAnalysis.candidates[passIndex % cachedAnalysis.candidates.length]
      return {
        clipStart: cand.clipStart,
        clipDuration: cand.clipDuration,
        musicalSection: cand.section,
        segments: [{ start: cand.clipStart, duration: cand.clipDuration, label: cand.section }]
      }
    }

    // 3. Default single-segment configuration
    if (passIndex === 0) {
      const start = Math.max(0, Number(song.clipStart) || 0)
      const dur = Math.max(2, Number(song.clipDuration) || 20)
      const sec = song.musicalSection || MUSICAL_SECTIONS.CHORUS
      return {
        clipStart: start,
        clipDuration: dur,
        musicalSection: sec,
        segments: [{ start, duration: dur, label: sec }]
      }
    }

    if (Array.isArray(song.clipVariations) && song.clipVariations.length > 0) {
      const v = song.clipVariations[(passIndex - 1) % song.clipVariations.length]
      const start = Math.max(0, Number(v.clipStart) ?? Number(song.clipStart) ?? 0)
      const dur = Math.max(2, Number(v.clipDuration) || Number(song.clipDuration) || 15)
      const sec = v.musicalSection || song.musicalSection || MUSICAL_SECTIONS.VERSE
      return {
        clipStart: start,
        clipDuration: dur,
        musicalSection: sec,
        segments: [{ start, duration: dur, label: sec }]
      }
    }

    const baseStart = Math.max(0, Number(song.clipStart) || 0)
    const baseDur = Math.max(4, Number(song.clipDuration) || 20)
    const altDurations = [15, 12, 18, 10]
    const altSections = [
      MUSICAL_SECTIONS.VERSE,
      MUSICAL_SECTIONS.INTRO,
      MUSICAL_SECTIONS.PRE_CHORUS,
      MUSICAL_SECTIONS.OUTRO
    ]
    const offset = passIndex === 1 ? Math.max(0, baseStart - 12) : baseStart + (passIndex * 6)
    const dur = Math.min(baseDur, altDurations[(passIndex - 1) % altDurations.length])
    const sec = altSections[(passIndex - 1) % altSections.length]
    return {
      clipStart: offset,
      clipDuration: dur,
      musicalSection: sec,
      segments: [{ start: offset, duration: dur, label: sec }]
    }
  }

  #buildChoices({ targetSong, distractorPool, targetPosition, avoidDistractorKey }) {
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

    const choices = new Array(4)
    choices[targetPosition] = correctAnswer
    let dIdx = 0
    for (let slot = 0; slot < 4; slot++) {
      if (slot === targetPosition) continue
      choices[slot] = picked[dIdx++].title
    }

    const avgSim = Math.round(picked.reduce((acc, x) => acc + x.sim, 0) / picked.length)
    return {
      choices,
      correctAnswer,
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
