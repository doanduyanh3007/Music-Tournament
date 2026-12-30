import { MUSICAL_SECTIONS, QUESTION_TYPES } from './types.js'

const CLIP_VARIATIONS = [
  { section: MUSICAL_SECTIONS.CHORUS, offset: 0, duration: 20 },
  { section: MUSICAL_SECTIONS.INTRO, offset: -40, duration: 15 },
  { section: MUSICAL_SECTIONS.PRE_CHORUS, offset: -16, duration: 16 },
  { section: MUSICAL_SECTIONS.VERSE, offset: -28, duration: 12 },
  { section: MUSICAL_SECTIONS.OUTRO, offset: 22, duration: 14 }
]

const PROMPT_BY_TYPE = Object.freeze({
  [QUESTION_TYPES.SONG]: 'Which anime song is playing?',
  [QUESTION_TYPES.ANIME]: 'Which anime series features this song?',
  [QUESTION_TYPES.ARTIST]: 'Who performs this anime track?',
  [QUESTION_TYPES.CATEGORY]: 'What type of anime theme is this?'
})

const CATEGORY_CHOICES = ['OP', 'ED', 'Insert Song', 'Character Song']

/**
 * Generates quiz questions for 20, 50, 100 or custom session lengths.
 * Supports reusing the same song across different question types and clip settings,
 * computes distractor similarity, and preloads next question metadata.
 */
export class QuestionManager {
  constructor(songDatabase, difficultyService) {
    this.songDatabase = songDatabase
    this.difficultyService = difficultyService
  }

  /**
   * Builds a list of configured questions of any positive length.
   */
  generateSessionQuestions({
    count = 20,
    categoryMode = 'MIXED',
    songsOverride = null,
    hintsEnabled = true
  } = {}) {
    const targetCount = Math.max(1, Math.min(500, Math.floor(Number(count) || 20)))
    const pool = songsOverride && songsOverride.length > 0
      ? songsOverride
      : this.songDatabase.getAvailable()

    if (pool.length === 0) {
      throw new Error('No playable songs available in the database.')
    }

    const questions = []
    const allowedTypes = this.#resolveAllowedTypes(categoryMode)
    const shuffledPool = shuffleArray([...pool])

    for (let i = 0; i < targetCount; i++) {
      const song = shuffledPool[i % shuffledPool.length]
      const passIndex = Math.floor(i / shuffledPool.length)

      // Rotate question type and clip variation on repeated passes so each question is distinct
      const questionType = allowedTypes[(i + passIndex) % allowedTypes.length]
      const clipConfig = this.#selectClipConfig(song, passIndex)

      const { choices, correctAnswer, similarityScore } = this.#buildChoices(song, questionType, pool)
      const questionKey = `${song.id}:${questionType}:${clipConfig.musicalSection}:${clipConfig.clipDuration}`

      const difficultyEval = this.difficultyService.evaluateQuestionDifficulty({
        song,
        questionKey,
        clipDuration: clipConfig.clipDuration,
        musicalSection: clipConfig.musicalSection,
        choiceSimilarity: similarityScore,
        hintsAvailable: hintsEnabled
      })

      questions.push({
        questionId: `q-${i + 1}-${song.id}-${passIndex}`,
        questionNumber: i + 1,
        questionKey,
        songId: song.id,
        songSnapshot: { ...song },
        questionType,
        prompt: PROMPT_BY_TYPE[questionType] || PROMPT_BY_TYPE[QUESTION_TYPES.SONG],
        choices,
        correctAnswer,
        choiceSimilarity: similarityScore,
        clipStart: clipConfig.clipStart,
        clipDuration: clipConfig.clipDuration,
        musicalSection: clipConfig.musicalSection,
        hintAvailable: hintsEnabled,
        lyricsHint: song.lyricsHint || `From "${song.animeTitle}" (${song.category})`,
        questionDifficulty: difficultyEval.score,
        questionDifficultyLevel: difficultyEval.level,
        difficultyBreakdown: difficultyEval
      })
    }

    return questions
  }

  #resolveAllowedTypes(categoryMode) {
    if (Object.values(QUESTION_TYPES).includes(categoryMode)) {
      return [categoryMode]
    }
    // Mixed favors Song Quiz (60%) while mixing Anime, Artist, and Category quizzes
    return [
      QUESTION_TYPES.SONG,
      QUESTION_TYPES.SONG,
      QUESTION_TYPES.ANIME,
      QUESTION_TYPES.SONG,
      QUESTION_TYPES.ARTIST,
      QUESTION_TYPES.CATEGORY
    ]
  }

  #selectClipConfig(song, passIndex) {
    if (passIndex === 0) {
      return {
        clipStart: Math.max(0, song.clipStart ?? 0),
        clipDuration: Math.max(4, song.clipDuration ?? 20),
        musicalSection: song.musicalSection || MUSICAL_SECTIONS.CHORUS
      }
    }
    const variation = CLIP_VARIATIONS[passIndex % CLIP_VARIATIONS.length]
    const computedStart = Math.max(0, (song.clipStart ?? 40) + variation.offset)
    return {
      clipStart: computedStart,
      clipDuration: variation.duration,
      musicalSection: variation.section
    }
  }

  #buildChoices(targetSong, questionType, pool) {
    if (questionType === QUESTION_TYPES.CATEGORY) {
      const correctAnswer = CATEGORY_CHOICES.includes(targetSong.category)
        ? targetSong.category
        : 'OP'
      return {
        choices: shuffleArray([...CATEGORY_CHOICES]),
        correctAnswer,
        similarityScore: 55
      }
    }

    const field = questionType === QUESTION_TYPES.ANIME
      ? 'animeTitle'
      : questionType === QUESTION_TYPES.ARTIST
        ? 'artist'
        : 'title'

    const correctAnswer = targetSong[field]
    const candidates = []
    const seen = new Set([normalizeText(correctAnswer)])

    // Score similarity against target song so distractors can be measured accurately
    const scoredOthers = pool
      .filter((s) => s.id !== targetSong.id)
      .map((s) => ({
        value: s[field],
        song: s,
        sim: this.#computeSongSimilarity(targetSong, s)
      }))

    for (const item of shuffleArray(scoredOthers)) {
      const norm = normalizeText(item.value)
      if (!norm || seen.has(norm)) continue
      seen.add(norm)
      candidates.push(item)
      if (candidates.length === 3) break
    }

    // Fallback distractors if user deleted most songs down to <4
    const fallbackValues = questionType === QUESTION_TYPES.ANIME
      ? ['Spy x Family', 'Chainsaw Man', 'Attack on Titan', 'Bocchi the Rock!']
      : questionType === QUESTION_TYPES.ARTIST
        ? ['YOASOBI', 'LiSA', 'Kessoku Band', 'Kenshi Yonezu']
        : ['Blue Bird', 'Inferno', 'Crossing Field', 'Again']

    for (const fb of fallbackValues) {
      if (candidates.length >= 3) break
      if (!seen.has(normalizeText(fb))) {
        seen.add(normalizeText(fb))
        candidates.push({ value: fb, sim: 25 })
      }
    }

    const avgSimilarity = candidates.length > 0
      ? Math.round(candidates.reduce((acc, c) => acc + c.sim, 0) / candidates.length)
      : 35

    const choices = shuffleArray([correctAnswer, ...candidates.map((c) => c.value)])
    return {
      choices,
      correctAnswer,
      similarityScore: avgSimilarity
    }
  }

  #computeSongSimilarity(a, b) {
    let score = 18
    if (normalizeText(a.animeTitle) === normalizeText(b.animeTitle)) score += 35
    if (normalizeText(a.artist) === normalizeText(b.artist)) score += 30
    if (a.category === b.category) score += 10
    if (a.era && b.era && a.era === b.era) score += 10
    const sharedTags = (a.genreTags || []).filter((t) => (b.genreTags || []).includes(t))
    score += Math.min(20, sharedTags.length * 10)
    return Math.min(100, score)
  }

  /**
   * Preloads lightweight metadata for the upcoming question (e.g., thumbnail / oEmbed check)
   * without mounting or playing its video player.
   */
  preloadNextMetadata(nextQuestion) {
    if (!nextQuestion) return null
    return {
      questionId: nextQuestion.questionId,
      songId: nextQuestion.songId,
      videoSourceType: nextQuestion.songSnapshot?.videoSourceType,
      clipStart: nextQuestion.clipStart,
      clipDuration: nextQuestion.clipDuration
    }
  }
}

function normalizeText(value) {
  return String(value || '').trim().toLowerCase()
}

export function shuffleArray(arr) {
  const copy = [...arr]
  for (let i = copy.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[copy[i], copy[j]] = [copy[j], copy[i]]
  }
  return copy
}
