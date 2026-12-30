import { MUSICAL_SECTIONS, createSafeStorage } from './types.js'
import { DifficultyEvaluationService } from './DifficultyEvaluationService.js'

const STORAGE_KEY = 'animeMusicQuiz.songDatabase.v1'

/**
 * Curated anime music catalog with authorized YouTube video URLs,
 * configurable clip segments, lyrics clues, and metadata.
 */
export const DEFAULT_ANIME_SONGS = [
  {
    id: 'song-bocchi-seishun',
    title: 'Seishun Complex (青春コンプレックス)',
    animeTitle: 'Bocchi the Rock!',
    artist: 'Kessoku Band',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=dlSbEP4V-gI',
    videoSourceType: 'youtube',
    clipStart: 48,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 90,
    recognizability: 92,
    popularity: 94,
    era: '2020s',
    genreTags: ['J-Rock', 'Band'],
    lyricsHint: '“Gather up these dark clouds and beat them down—let the sound echo!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-bocchi-seiza',
    title: 'If I Could Be a Constellation (星座になれたら)',
    animeTitle: 'Bocchi the Rock!',
    artist: 'Kessoku Band',
    category: 'Insert Song',
    videoUrl: 'https://www.youtube.com/watch?v=wSTbdqo-j74',
    videoSourceType: 'youtube',
    clipStart: 56,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 84,
    recognizability: 86,
    popularity: 90,
    era: '2020s',
    genreTags: ['J-Rock', 'Band'],
    lyricsHint: '“Linking stars together under the night sky to form a bright constellation.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-oshinoko-idol',
    title: 'Idol (アイドル)',
    animeTitle: 'Oshi no Ko',
    artist: 'YOASOBI',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=ZRtdQ81jPUQ',
    videoSourceType: 'youtube',
    clipStart: 42,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 98,
    recognizability: 98,
    popularity: 99,
    era: '2020s',
    genreTags: ['J-Pop', 'Electronic'],
    lyricsHint: '“With an invincible smile lighting up the media—you are the ultimate star.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-frieren-yuusha',
    title: 'Yuusha (勇者)',
    animeTitle: 'Frieren: Beyond Journey’s End',
    artist: 'YOASOBI',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=OIBODIPC_8Y',
    videoSourceType: 'youtube',
    clipStart: 55,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 90,
    recognizability: 88,
    popularity: 92,
    era: '2020s',
    genreTags: ['J-Pop', 'Fantasy'],
    lyricsHint: '“Walking the path once traveled with the hero, gathering small memories.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-frieren-haru',
    title: 'Haru (晴る)',
    animeTitle: 'Frieren: Beyond Journey’s End',
    artist: 'Yorushika',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=CkvWJNt77mU',
    videoSourceType: 'youtube',
    clipStart: 52,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 82,
    recognizability: 84,
    popularity: 88,
    era: '2020s',
    genreTags: ['J-Rock', 'Alternative'],
    lyricsHint: '“Clear the skies until the sun shines brightly through the rain.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-eva-cruel',
    title: 'A Cruel Angel’s Thesis (残酷な天使のテーゼ)',
    animeTitle: 'Neon Genesis Evangelion',
    artist: 'Yoko Takahashi',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=nU21rCWkuJw',
    videoSourceType: 'youtube',
    clipStart: 45,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 97,
    recognizability: 98,
    popularity: 99,
    era: '1990s',
    genreTags: ['Anisong', 'Synth-Pop'],
    lyricsHint: '“Young boy, become a legend—shine brightly like a cruel angel.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-ds-gurenge',
    title: 'Gurenge (紅蓮華)',
    animeTitle: 'Demon Slayer: Kimetsu no Yaiba',
    artist: 'LiSA',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=CwkzK-F0Y00',
    videoSourceType: 'youtube',
    clipStart: 54,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 95,
    recognizability: 95,
    popularity: 97,
    era: '2010s',
    genreTags: ['J-Rock', 'Action'],
    lyricsHint: '“Bloom proudly, crimson lotus—illuminating fate with a roaring blade.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-jjk-kaikai',
    title: 'Kaikai Kitan (廻廻奇譚)',
    animeTitle: 'Jujutsu Kaisen',
    artist: 'Eve',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=1tk1pqwrOys',
    videoSourceType: 'youtube',
    clipStart: 50,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 92,
    recognizability: 91,
    popularity: 95,
    era: '2020s',
    genreTags: ['J-Rock', 'Action'],
    lyricsHint: '“Swallowing curses and darkness, keep running through the twisted tale.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-jjk-specialz',
    title: 'SPECIALZ',
    animeTitle: 'Jujutsu Kaisen',
    artist: 'King Gnu',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=fhzKLBZWk3c',
    videoSourceType: 'youtube',
    clipStart: 47,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 91,
    recognizability: 92,
    popularity: 95,
    era: '2020s',
    genreTags: ['J-Rock', 'Alternative'],
    lyricsHint: '“You are my special—dancing wildly inside a chaotic Shibuya night.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-csm-kickback',
    title: 'KICK BACK',
    animeTitle: 'Chainsaw Man',
    artist: 'Kenshi Yonezu',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=M2cckDmNLMI',
    videoSourceType: 'youtube',
    clipStart: 40,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 93,
    recognizability: 94,
    popularity: 96,
    era: '2020s',
    genreTags: ['J-Rock', 'Chaos'],
    lyricsHint: '“Effort, future, a beautiful star—rev up the engine and chase happiness!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-aot-guren',
    title: 'Guren no Yumiya (紅蓮の弓矢)',
    animeTitle: 'Attack on Titan',
    artist: 'Linked Horizon',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=XMXgHfHxKVM',
    videoSourceType: 'youtube',
    clipStart: 25,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 94,
    recognizability: 95,
    popularity: 96,
    era: '2010s',
    genreTags: ['Symphonic Rock', 'Action'],
    lyricsHint: '“Are we the prey? No, we are the hunters—crimson bow and arrow!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-aot-rumbling',
    title: 'The Rumbling',
    animeTitle: 'Attack on Titan',
    artist: 'SiM',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=DSBrH_v7wN8',
    videoSourceType: 'youtube',
    clipStart: 44,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 88,
    recognizability: 90,
    popularity: 91,
    era: '2020s',
    genreTags: ['Metal', 'Action'],
    lyricsHint: '“If I lose it all, slip and fall—never look away!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-yourname-zenzen',
    title: 'Zenzenzense (前前前世)',
    animeTitle: 'Your Name (Kimi no Na wa)',
    artist: 'RADWIMPS',
    category: 'Insert Song',
    videoUrl: 'https://www.youtube.com/watch?v=PDSkFeMVNFs',
    videoSourceType: 'youtube',
    clipStart: 62,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 94,
    recognizability: 94,
    popularity: 96,
    era: '2010s',
    genreTags: ['J-Rock', 'Movie'],
    lyricsHint: '“Searching for you since past-past-past lives across time and comets.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-steins-hacking',
    title: 'Hacking to the Gate',
    animeTitle: 'Steins;Gate',
    artist: 'Kanako Itou',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=dd7BILZcYAY',
    videoSourceType: 'youtube',
    clipStart: 38,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 78,
    recognizability: 82,
    popularity: 85,
    era: '2010s',
    genreTags: ['Anisong', 'Sci-Fi'],
    lyricsHint: '“Beyond the billions of worldlines, reach the one unchangeable choice.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-bebop-tank',
    title: 'Tank!',
    animeTitle: 'Cowboy Bebop',
    artist: 'The Seatbelts',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=EL-D9LrFJd4',
    videoSourceType: 'youtube',
    clipStart: 0,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.INTRO,
    familiarity: 88,
    recognizability: 94,
    popularity: 92,
    era: '1990s',
    genreTags: ['Jazz', 'Classic'],
    lyricsHint: '“3, 2, 1—let’s jam! Explosive big-band brass horns.”',
    instrumentalUrl: 'https://www.youtube.com/watch?v=EL-D9LrFJd4',
    availabilityStatus: 'available'
  },
  {
    id: 'song-mygo-hitoshizuku',
    title: 'Hitoshizuku (壱雫空)',
    animeTitle: 'BanG Dream! It’s MyGO!!!!!',
    artist: 'MyGO!!!!!',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=6R6nQ6J1s6s',
    videoSourceType: 'youtube',
    clipStart: 42,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 62,
    recognizability: 68,
    popularity: 72,
    era: '2020s',
    genreTags: ['J-Rock', 'Band'],
    lyricsHint: '“Even if we are lost and bruised, let a single droplet paint the sky.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-mygo-haruhikage',
    title: 'Haruhikage (春日影)',
    animeTitle: 'BanG Dream! It’s MyGO!!!!!',
    artist: 'MyGO!!!!!',
    category: 'Insert Song',
    videoUrl: 'https://www.youtube.com/watch?v=5k1R945d8P4',
    videoSourceType: 'youtube',
    clipStart: 48,
    clipDuration: 18,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 58,
    recognizability: 65,
    popularity: 70,
    era: '2020s',
    genreTags: ['J-Rock', 'Band'],
    lyricsHint: '“Why did you play that spring sunlight song here?!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-spyxfamily-mixed',
    title: 'Mixed Nuts (ミックスナッツ)',
    animeTitle: 'SPY x FAMILY',
    artist: 'Official HIGE DANdism',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=CbH2F0kXgTY',
    videoSourceType: 'youtube',
    clipStart: 46,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 88,
    recognizability: 89,
    popularity: 92,
    era: '2020s',
    genreTags: ['J-Pop', 'Jazz-Pop'],
    lyricsHint: '“A makeshift family hiding secrets like assorted nuts inside a bag.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-kaguya-daddy',
    title: 'DADDY ! DADDY ! DO !',
    animeTitle: 'Kaguya-sama: Love Is War',
    artist: 'Masayuki Suzuki feat. Airi Suzuki',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=2nZ43p1T2qQ',
    videoSourceType: 'youtube',
    clipStart: 35,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 86,
    recognizability: 89,
    popularity: 90,
    era: '2020s',
    genreTags: ['Funk', 'J-Pop'],
    lyricsHint: '“Wanting everything from you—funky brass love-war confession!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-fmab-again',
    title: 'Again',
    animeTitle: 'Fullmetal Alchemist: Brotherhood',
    artist: 'YUI',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=cGcoZh3MIiY',
    videoSourceType: 'youtube',
    clipStart: 44,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 90,
    recognizability: 91,
    popularity: 93,
    era: '2000s',
    genreTags: ['J-Rock', 'Classic'],
    lyricsHint: '“Carry the sins and start over once more—cannot stop until reaching the truth.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-mob-99',
    title: '99',
    animeTitle: 'Mob Psycho 100',
    artist: 'MOB CHOIR',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=Bw-5Lka7gPE',
    videoSourceType: 'youtube',
    clipStart: 30,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 81,
    recognizability: 85,
    popularity: 86,
    era: '2010s',
    genreTags: ['J-Rock', 'Action'],
    lyricsHint: '“Counting up from 1 to 99—your life is your own!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-dandadan-otonoke',
    title: 'Otonoke (オトノケ)',
    animeTitle: 'DAN DA DAN',
    artist: 'Creepy Nuts',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=a4na2opArGY',
    videoSourceType: 'youtube',
    clipStart: 38,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 89,
    recognizability: 92,
    popularity: 94,
    era: '2020s',
    genreTags: ['Hip-Hop', 'Electronic'],
    lyricsHint: '“Haunting rhythm creeping through headphones—aliens and spirits collide!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-violet-sincerely',
    title: 'Sincerely',
    animeTitle: 'Violet Evergarden',
    artist: 'TRUE',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=uwph0dv9E6U',
    videoSourceType: 'youtube',
    clipStart: 50,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 75,
    recognizability: 78,
    popularity: 82,
    era: '2010s',
    genreTags: ['Orchestral', 'Ballad'],
    lyricsHint: '“Trying to understand the meaning of those words typed in every letter.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-angelbeats-my-soul',
    title: 'My Soul, Your Beats!',
    animeTitle: 'Angel Beats!',
    artist: 'Lia',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=Gqxm--Wq82Y',
    videoSourceType: 'youtube',
    clipStart: 55,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 74,
    recognizability: 80,
    popularity: 83,
    era: '2010s',
    genreTags: ['Anisong', 'Piano'],
    lyricsHint: '“Waking up to the rhythm of delicate piano keys in the afterlife.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-codegeass-colors',
    title: 'COLORS',
    animeTitle: 'Code Geass',
    artist: 'FLOW',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=G8CFuZ9MseQ',
    videoSourceType: 'youtube',
    clipStart: 42,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 84,
    recognizability: 88,
    popularity: 89,
    era: '2000s',
    genreTags: ['J-Rock', 'Mecha'],
    lyricsHint: '“JIBUN WO! Paint the changing world with your own colors.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-naruto-silhouette',
    title: 'Silhouette (シルエット)',
    animeTitle: 'Naruto Shippuden',
    artist: 'KANA-BOON',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=dlFA0Zq1k2A',
    videoSourceType: 'youtube',
    clipStart: 48,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 93,
    recognizability: 94,
    popularity: 95,
    era: '2010s',
    genreTags: ['J-Rock', 'Action'],
    lyricsHint: '“Nothing at all, nothing at all—running forward remembering what remains.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-sololeveling-level',
    title: 'LEveL',
    animeTitle: 'Solo Leveling',
    artist: 'SawanoHiroyuki[nZk]:TOMORROW X TOGETHER',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=3X-k9n49gW4',
    videoSourceType: 'youtube',
    clipStart: 45,
    clipDuration: 18,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 76,
    recognizability: 79,
    popularity: 84,
    era: '2020s',
    genreTags: ['Electronic', 'Action'],
    lyricsHint: '“Rise from the weakest rank—break past every gate and level up!”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-tokyo-unravel',
    title: 'Unravel',
    animeTitle: 'Tokyo Ghoul',
    artist: 'TK from Ling tosite sigure',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=7aMOurgDB-o',
    videoSourceType: 'youtube',
    clipStart: 58,
    clipDuration: 22,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 94,
    recognizability: 96,
    popularity: 96,
    era: '2010s',
    genreTags: ['J-Rock', 'Dark'],
    lyricsHint: '“Tell me, tell me—who is inside of me in this crumbling world?”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-mha-peace-sign',
    title: 'Peace Sign (ピースサイン)',
    animeTitle: 'My Hero Academia',
    artist: 'Kenshi Yonezu',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=9aJVr5tTTWk',
    videoSourceType: 'youtube',
    clipStart: 42,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 88,
    recognizability: 90,
    popularity: 92,
    era: '2010s',
    genreTags: ['J-Rock', 'Action'],
    lyricsHint: '“Raise a peace sign high as the story of a hero takes flight.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-madoka-connect',
    title: 'Connect (コネクト)',
    animeTitle: 'Puella Magi Madoka Magica',
    artist: 'ClariS',
    category: 'OP',
    videoUrl: 'https://www.youtube.com/watch?v=OrgpX-_bFx4',
    videoSourceType: 'youtube',
    clipStart: 46,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 78,
    recognizability: 82,
    popularity: 84,
    era: '2010s',
    genreTags: ['J-Pop', 'Magical Girl'],
    lyricsHint: '“Keeping that promise made in the past—never letting go of your hand.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-clannad-dango',
    title: 'Dango Daikazoku (だんご大家族)',
    animeTitle: 'CLANNAD',
    artist: 'Chata',
    category: 'ED',
    videoUrl: 'https://www.youtube.com/watch?v=0I6xkVRWzCY',
    videoSourceType: 'youtube',
    clipStart: 20,
    clipDuration: 20,
    musicalSection: MUSICAL_SECTIONS.VERSE,
    familiarity: 76,
    recognizability: 84,
    popularity: 82,
    era: '2000s',
    genreTags: ['Ballad', 'Slice of Life'],
    lyricsHint: '“Friendly round dumplings holding hands together as one big family.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  },
  {
    id: 'song-konosuba-chiisana',
    title: 'Chiisana Boukensha (ちいさな冒険者)',
    animeTitle: 'KonoSuba',
    artist: 'Aqua, Megumin, Darkness',
    category: 'ED',
    videoUrl: 'https://www.youtube.com/watch?v=vA2P5xG7C3Q',
    videoSourceType: 'youtube',
    clipStart: 30,
    clipDuration: 18,
    musicalSection: MUSICAL_SECTIONS.CHORUS,
    familiarity: 66,
    recognizability: 70,
    popularity: 75,
    era: '2010s',
    genreTags: ['Acoustic', 'Comedy'],
    lyricsHint: '“Walking home along the muddy road at sunset after a clumsy quest.”',
    instrumentalUrl: '',
    availabilityStatus: 'available'
  }
]

/**
 * Infers video source type from URL if not explicitly provided.
 */
export function inferVideoSourceType(url) {
  const value = String(url || '').trim()
  if (/youtube\.com|youtu\.be/i.test(value)) return 'youtube'
  if (/\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(value)) return 'mp4'
  return 'mp4'
}

/**
 * Extracts YouTube video ID from standard watch, short, or embed URLs.
 */
export function extractYouTubeId(url) {
  const value = String(url || '').trim()
  if (!value) return ''
  const match = value.match(/(?:youtube\.com\/(?:watch\?v=|embed\/|shorts\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/)
  return match ? match[1] : ''
}

/**
 * Service managing the persistent Anime Song Database (CRUD, filtering, import/export).
 */
export class SongDatabaseService {
  constructor(storage = null, difficultyService = null) {
    this.storage = createSafeStorage(storage)
    this.difficultyService = difficultyService || new DifficultyEvaluationService(this.storage)
    this.songs = this.#load()
  }

  #enrichSong(raw) {
    const song = {
      id: raw.id || `song-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      title: String(raw.title || 'Untitled Song').trim(),
      animeTitle: String(raw.animeTitle || 'Unknown Anime').trim(),
      artist: String(raw.artist || 'Unknown Artist').trim(),
      category: String(raw.category || 'OP').trim(),
      videoUrl: String(raw.videoUrl || '').trim(),
      videoSourceType: raw.videoSourceType || inferVideoSourceType(raw.videoUrl),
      clipStart: Math.max(0, Number(raw.clipStart) || 0),
      clipDuration: Math.max(3, Math.min(60, Number(raw.clipDuration) || 20)),
      musicalSection: raw.musicalSection || MUSICAL_SECTIONS.CHORUS,
      familiarity: clamp100(raw.familiarity ?? 70),
      recognizability: clamp100(raw.recognizability ?? 70),
      popularity: clamp100(raw.popularity ?? 70),
      era: String(raw.era || '2020s').trim(),
      genreTags: Array.isArray(raw.genreTags) ? raw.genreTags : [],
      lyricsHint: String(raw.lyricsHint || '').trim(),
      instrumentalUrl: String(raw.instrumentalUrl || '').trim(),
      availabilityStatus: raw.availabilityStatus || (raw.videoUrl ? 'available' : 'unavailable')
    }

    const evalResult = this.difficultyService.evaluateSongDifficulty(song)
    song.songDifficulty = evalResult.score
    song.songDifficultyLevel = evalResult.level
    return song
  }

  #load() {
    try {
      const raw = this.storage.getItem(STORAGE_KEY)
      if (raw) {
        const parsed = JSON.parse(raw)
        if (Array.isArray(parsed) && parsed.length > 0) {
          return parsed.map((s) => this.#enrichSong(s))
        }
      }
    } catch {
      // Fallback to default seed list
    }
    const seeded = DEFAULT_ANIME_SONGS.map((s) => this.#enrichSong(s))
    this.#save(seeded)
    return seeded
  }

  #save(list = this.songs) {
    try {
      this.storage.setItem(STORAGE_KEY, JSON.stringify(list))
    } catch {
      // Ignore storage quota errors
    }
  }

  getAll() {
    return this.songs.map((s) => this.#enrichSong(s))
  }

  getAvailable() {
    return this.getAll().filter((s) => s.availabilityStatus !== 'unavailable' && Boolean(s.videoUrl))
  }

  getById(songId) {
    const found = this.songs.find((s) => s.id === songId)
    return found ? this.#enrichSong(found) : null
  }

  addSong(songInput) {
    if (!songInput?.title?.trim()) throw new Error('Song title is required.')
    if (!songInput?.videoUrl?.trim()) throw new Error('Video URL (YouTube or MP4) is required.')
    const enriched = this.#enrichSong({
      ...songInput,
      id: songInput.id || `song-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`
    })
    this.songs = [enriched, ...this.songs]
    this.#save()
    return enriched
  }

  updateSong(songId, updates) {
    const idx = this.songs.findIndex((s) => s.id === songId)
    if (idx === -1) throw new Error(`Song not found: ${songId}`)
    const merged = this.#enrichSong({ ...this.songs[idx], ...updates, id: songId })
    this.songs[idx] = merged
    this.#save()
    return merged
  }

  removeSong(songId) {
    const before = this.songs.length
    this.songs = this.songs.filter((s) => s.id !== songId)
    if (this.songs.length !== before) this.#save()
    return this.songs.length !== before
  }

  setAvailability(songId, status) {
    const idx = this.songs.findIndex((s) => s.id === songId)
    if (idx === -1) return null
    this.songs[idx] = this.#enrichSong({ ...this.songs[idx], availabilityStatus: status })
    this.#save()
    return this.songs[idx]
  }

  importSongs(jsonArray, { replace = false } = {}) {
    if (!Array.isArray(jsonArray)) throw new Error('Expected an array of songs.')
    const normalized = jsonArray.map((s) => this.#enrichSong(s))
    if (replace) {
      this.songs = normalized
    } else {
      const existingIds = new Set(this.songs.map((s) => s.id))
      const newOnes = normalized.filter((s) => !existingIds.has(s.id))
      this.songs = [...newOnes, ...this.songs]
    }
    this.#save()
    return this.getAll()
  }

  resetToDefaults() {
    this.songs = DEFAULT_ANIME_SONGS.map((s) => this.#enrichSong(s))
    this.#save()
    return this.getAll()
  }
}

function clamp100(n) {
  return Math.max(0, Math.min(100, Number(n) || 0))
}
