<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useDetectivePlayerStore } from './stores/useDetectivePlayerStore.js'
import { useDetectiveAudio } from './audio/AudioManager.js'
import DetectiveAudioSettings from './audio/DetectiveAudioSettings.vue'
import './detective.css'

const store = useDetectivePlayerStore()
const audio = useDetectiveAudio()
const audioSettingsOpen = ref(false)

// Lobby & error/notice states
const joinCodeInput = ref('')
const nameInput = ref(store.displayName)
const errMsg = ref('')
const boardToast = ref('')
let toastTimer = null

// Screen flow: 'duty' (Vào ca trực) -> 'call' (Cuộc gọi báo án) -> 'board' (Bảng ghim điều tra)
const introStep = ref('duty') // 'duty' | 'call' | 'board'
const currentClock = ref('')
const selectedChapterOrder = ref(1)
const activeQuestionCode = ref('')
const revealedHints = ref([])
const hintExpanded = ref(false)
const selectedConfrontAngles = ref([])

// Corkboard Viewport (Pan & Zoom)
const viewportRef = ref(null)
const zoom = ref(0.85)
const pan = reactive({ x: 80, y: 46 })
const draggingBoard = ref(false)
const boardDragStart = reactive({ x: 0, y: 0, panX: 0, panY: 0 })

// Card positions, red strings, sealed folders, viewed docs (persisted per roomCode)
const cardPositions = ref({})
const redStrings = ref([])
const unsealedFolders = ref([])
const viewedDocs = ref([])
const connectingFrom = ref(null)

// Active Card Dragging
const draggingCard = ref(null)

// Modals / Drawers
const openedDocCode = ref(null)
const openedCharCode = ref(null)
const activeDrawer = ref('') // '' | 'submit' | 'boardInfo' | 'teamNotes' | 'settings'
const submitSubTab = ref('questions') // 'questions' | 'confront'

// Investigation Forms
const hlForm = ref({ quoteText: '', noteText: '', visibility: 'SHARED', color: 'crimson' })
const noteForm = ref({ title: '', content: '', linkedDocCode: '', linkedHypothesisCode: '' })
const decisionInputs = ref({})
const confrontForm = ref({
  accusedCharCode: '',
  accompliceCharCodes: '',
  supportingEvidenceCodes: [],
  reasoningSummary: ''
})

let pollTimer = null
let clockTimer = null

function updateClockString() {
  const d = new Date()
  const hh = String(d.getHours()).padStart(2, '0')
  const mm = String(d.getMinutes()).padStart(2, '0')
  currentClock.value = `${hh} : ${mm}`
}

function showToast(msg) {
  boardToast.value = msg
  if (toastTimer) clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    boardToast.value = ''
  }, 3600)
}

function storageKey(suffix) {
  const code = store.activeRoom?.roomCode || 'default'
  return `ckat_room_${code}_${suffix}`
}

function loadRoomUiState() {
  if (!store.activeRoom) return
  try {
    cardPositions.value = JSON.parse(localStorage.getItem(storageKey('pos')) || '{}')
    redStrings.value = JSON.parse(localStorage.getItem(storageKey('strings')) || '[]')
    unsealedFolders.value = JSON.parse(localStorage.getItem(storageKey('unsealed')) || '[]')
    viewedDocs.value = JSON.parse(localStorage.getItem(storageKey('viewed')) || '[]')
    revealedHints.value = JSON.parse(localStorage.getItem(storageKey('hints')) || '[]')
    const skippedIntro = localStorage.getItem(storageKey('intro_done')) === '1'
    introStep.value = skippedIntro ? 'board' : 'duty'
  } catch {
    cardPositions.value = {}
    redStrings.value = []
    unsealedFolders.value = []
    viewedDocs.value = []
    revealedHints.value = []
    introStep.value = 'duty'
  }
  selectedChapterOrder.value = store.activeRoom.currentChapterOrder || 1
  ensureDefaultPositions()
}

function saveRoomUiState() {
  if (!store.activeRoom) return
  try {
    localStorage.setItem(storageKey('pos'), JSON.stringify(cardPositions.value))
    localStorage.setItem(storageKey('strings'), JSON.stringify(redStrings.value))
    localStorage.setItem(storageKey('unsealed'), JSON.stringify(unsealedFolders.value))
    localStorage.setItem(storageKey('viewed'), JSON.stringify(viewedDocs.value))
    localStorage.setItem(storageKey('hints'), JSON.stringify(revealedHints.value))
  } catch {}
}

function startDutyCall() {
  audio.unlock()
  introStep.value = 'call'
  audio.playSfx('phone_ring')
}

function enterCorkboard() {
  audio.unlock()
  audio.playSfx('folder_unseal')
  introStep.value = 'board'
  try {
    localStorage.setItem(storageKey('intro_done'), '1')
  } catch {}
  resetBoardView()
}

let roomNotifySnapshot = null

function syncAudioZone() {
  const room = store.activeRoom
  if (!room) {
    audio.setZone(audio.AUDIO_ZONES.HOME)
    return
  }
  const summary = room.caseDetail?.summary || null
  if (introStep.value === 'duty' || introStep.value === 'call') {
    audio.setZone(audio.AUDIO_ZONES.BRIEFING, summary)
    return
  }
  if (openedDocCode.value) {
    audio.setZone(audio.AUDIO_ZONES.READING, summary)
    return
  }
  if (activeDrawer.value === 'submit') {
    if (room.confrontation && submitSubTab.value === 'confront') {
      audio.setZone(audio.AUDIO_ZONES.ENDING, summary)
    } else {
      audio.setZone(audio.AUDIO_ZONES.CONFRONTATION, summary)
    }
    return
  }
  audio.setZone(audio.AUDIO_ZONES.INVESTIGATION, summary)
}

onMounted(() => {
  audio.loadSettingsForPlayer(store.playerKey)
  updateClockString()
  clockTimer = setInterval(updateClockString, 15000)
  store.fetchPublishedCases()
  syncAudioZone()
  pollTimer = setInterval(() => {
    if (store.activeRoom) {
      store.refreshRoom().catch(() => {})
    }
  }, 3500)
})

onUnmounted(() => {
  if (pollTimer) clearInterval(pollTimer)
  if (clockTimer) clearInterval(clockTimer)
  if (toastTimer) clearTimeout(toastTimer)
  audio.stopAllBackground()
})

watch(
  [
    () => store.activeRoom?.roomCode,
    introStep,
    openedDocCode,
    activeDrawer,
    submitSubTab,
    () => store.activeRoom?.confrontation?.id
  ],
  () => {
    syncAudioZone()
  }
)

watch(
  () => store.activeRoom,
  room => {
    if (!room) {
      roomNotifySnapshot = null
      return
    }
    const snap = {
      roomCode: room.roomCode,
      players: room.players?.length || 0,
      docs: visibleDocuments.value.length,
      chapter: room.currentChapterOrder || 1,
      consensusCount: (room.teamDecisions || []).filter(d => d.consensusReached).length,
      hasConfrontation: Boolean(room.confrontation)
    }
    if (!roomNotifySnapshot || roomNotifySnapshot.roomCode !== snap.roomCode) {
      roomNotifySnapshot = snap
      return
    }
    if (snap.hasConfrontation && !roomNotifySnapshot.hasConfrontation) {
      audio.playSfx('case_complete')
    } else if (snap.chapter > roomNotifySnapshot.chapter) {
      audio.playSfx('chapter_unlock')
    } else if (snap.docs > roomNotifySnapshot.docs) {
      audio.playSfx('doc_new')
    } else if (snap.consensusCount > roomNotifySnapshot.consensusCount) {
      audio.playSfx('team_consensus')
    } else if (snap.players > roomNotifySnapshot.players) {
      audio.playSfx('player_join')
    }
    roomNotifySnapshot = snap
  },
  { deep: true }
)

watch(
  () => store.activeRoom?.roomCode,
  newCode => {
    if (newCode) {
      loadRoomUiState()
    }
  }
)

watch(
  () => store.activeRoom?.documents?.length,
  () => {
    if (store.activeRoom) ensureDefaultPositions()
  }
)

// Derived case data
const chapters = computed(() => store.activeRoom?.chaptersPackage?.chapters || [])

const unlockedChapters = computed(() => {
  const room = store.activeRoom
  if (!room) return []
  return chapters.value.filter(ch => ch.chapterOrder <= room.currentChapterOrder)
})

const unlockedDocCodes = computed(() => {
  const room = store.activeRoom
  if (!room) return new Set()
  const chCodes = new Set(unlockedChapters.value.map(c => c.chapterCode))
  const set = new Set()
  ;(room.chaptersPackage?.chapterDocuments || []).forEach(cd => {
    if (chCodes.has(cd.chapterCode)) set.add(cd.docCode)
  })
  return set
})

const visibleDocuments = computed(() => {
  const docs = store.activeRoom?.documents || []
  if (unlockedDocCodes.value.size === 0) return docs
  return docs.filter(d => unlockedDocCodes.value.has(d.docCode))
})

const docTypeLabelMap = {
  AUTOPSY_REPORT: { folderTitle: 'Khám nghiệm & Pháp y', short: 'PHÁP Y', defaultHeading: 'BIÊN BẢN KHÁM NGHIỆM TỬ THI' },
  FORENSIC_REPORT: { folderTitle: 'Hiện trường & Giám định', short: 'HIỆN TRƯỜNG', defaultHeading: 'BIÊN BẢN KHÁM NGHIỆM HIỆN TRƯỜNG' },
  WITNESS_STATEMENT: { folderTitle: 'Biên bản lời khai', short: 'LỜI KHAI', defaultHeading: 'BIÊN BẢN GHI LỜI KHAI' },
  SUSPECT_STATEMENT: { folderTitle: 'Biên bản thẩm vấn', short: 'THẨM VẤN', defaultHeading: 'BIÊN BẢN GHI LỜI KHAI' },
  CAMERA_LOG: { folderTitle: 'Camera & Dữ liệu số', short: 'CAMERA', defaultHeading: 'BIÊN BẢN TRÍCH XUẤT DỮ LIỆU CAMERA' },
  MESSAGE_LOG: { folderTitle: 'Điện thoại & Tin nhắn', short: 'TIN NHẮN', defaultHeading: 'BIÊN BẢN TRÍCH XUẤT TIN NHẮN' },
  FINANCIAL_RECORD: { folderTitle: 'Giao dịch & Tài chính', short: 'TÀI CHÍNH', defaultHeading: 'BÁO CÁO ĐỐI SOÁT TÀI CHÍNH' },
  SCHEDULE_LOG: { folderTitle: 'Nhật ký & Lịch trình', short: 'LỊCH TRÌNH', defaultHeading: 'NHẬT KÝ KIỂM SOÁT RA VÀO' },
  OTHER: { folderTitle: 'Hồ sơ bổ sung', short: 'HỒ SƠ', defaultHeading: 'TÀI LIỆU ĐIỀU TRA BỔ SUNG' }
}

function getDocTypeMeta(type) {
  return docTypeLabelMap[type] || docTypeLabelMap.OTHER
}

function parseOfficialDocument(doc) {
  const lines = (doc.contentBody || '').split(/\r?\n/)
  const meta = {
    agency: 'CƠ QUAN ĐIỀU TRA CKAT',
    unit: 'ĐỘI ĐIỀU TRA TỔNG HỢP',
    docNumber: `${store.activeRoom?.caseDetail?.summary?.caseCode || 'CKAT'}-${doc.docCode}`,
    placeDate: 'Hồ sơ lưu hành nội bộ (Hư cấu)',
    heading: getDocTypeMeta(doc.docType).defaultHeading,
    subHeading: `(Hồ sơ số ${doc.docCode})`,
    signerLeftLabel: doc.docType === 'WITNESS_STATEMENT' || doc.docType === 'SUSPECT_STATEMENT' ? 'NGƯỜI KHAI' : 'NGƯỜI CHỨNG KIẾN',
    signerLeftName: '',
    signerRightLabel: 'NGƯỜI LẬP BIÊN BẢN',
    signerRightName: 'Thượng úy Trần Minh Khoa',
    stampText: 'ĐỘI ĐIỀU TRA ★ CKAT (HƯ CẤU)'
  }

  const bodyLines = []
  for (const raw of lines) {
    const trimmed = raw.trim()
    if (trimmed.startsWith('CƠ QUAN:')) meta.agency = trimmed.slice(8).trim()
    else if (trimmed.startsWith('ĐƠN VỊ:')) meta.unit = trimmed.slice(7).trim()
    else if (trimmed.startsWith('SỐ:')) meta.docNumber = trimmed.slice(3).trim()
    else if (trimmed.startsWith('NGÀY LẬP:')) meta.placeDate = trimmed.slice(9).trim()
    else if (trimmed.startsWith('TIÊU ĐỀ:')) meta.heading = trimmed.slice(8).trim()
    else if (trimmed.startsWith('PHỤ ĐỀ:')) meta.subHeading = trimmed.slice(7).trim()
    else if (trimmed.startsWith('NGƯỜI KHAI:')) meta.signerLeftName = trimmed.slice(11).trim()
    else if (trimmed.startsWith('NGƯỜI LẬP:')) meta.signerRightName = trimmed.slice(10).trim()
    else bodyLines.push(raw)
  }

  // Group body lines into paragraphs, section titles, Q&A rows, and pipe tables
  const blocks = []
  let i = 0
  while (i < bodyLines.length) {
    const line = bodyLines[i].trim()
    if (!line) {
      i++
      continue
    }
    if (line.startsWith('|')) {
      const tableRows = []
      while (i < bodyLines.length && bodyLines[i].trim().startsWith('|')) {
        const rowLine = bodyLines[i].trim()
        const cells = rowLine.slice(1, rowLine.endsWith('|') ? -1 : undefined).split('|').map(c => c.trim())
        if (!cells.every(c => /^-+$/.test(c.replace(/:/g, '')))) {
          tableRows.push(cells)
        }
        i++
      }
      if (tableRows.length) {
        blocks.push({ type: 'table', headers: tableRows[0], rows: tableRows.slice(1) })
      }
      continue
    }
    if (/^(I|II|III|IV|V)\.\s+/.test(line)) {
      blocks.push({ type: 'section', text: line })
    } else if (line.startsWith('Hỏi:') || line.startsWith('Đáp:')) {
      const colonIdx = line.indexOf(':')
      blocks.push({ type: 'qa', speaker: line.slice(0, colonIdx + 1), text: line.slice(colonIdx + 1).trim() })
    } else if (/^\d+\.\s+[^.]+\./.test(line)) {
      const firstDot = line.indexOf('.', line.indexOf('.') + 1)
      blocks.push({ type: 'numbered', lead: line.slice(0, firstDot + 1), rest: line.slice(firstDot + 1).trim() })
    } else {
      blocks.push({ type: 'paragraph', text: line })
    }
    i++
  }

  return { meta, blocks }
}

const folderGroups = computed(() => {
  const map = new Map()
  visibleDocuments.value.forEach(d => {
    const key = d.docType || 'OTHER_DOSSIER'
    if (!map.has(key)) {
      map.set(key, {
        key,
        title: getDocTypeMeta(key).folderTitle,
        docs: []
      })
    }
    map.get(key).docs.push(d)
  })
  let idx = 1
  return Array.from(map.values()).map(g => ({
    ...g,
    hsCode: `HS-${String(idx++).padStart(2, '0')}`,
    isUnsealed: unsealedFolders.value.includes(g.key)
  }))
})

const sealedFolderGroups = computed(() => folderGroups.value.filter(g => !g.isUnsealed))

const visibleBoardDocs = computed(() => {
  const unsealedKeys = new Set(unsealedFolders.value)
  return visibleDocuments.value.filter(d => unsealedKeys.has(d.docType || 'OTHER_DOSSIER'))
})

const characters = computed(() => store.activeRoom?.caseDetail?.characters || [])

const visibleQuestions = computed(() => {
  const chCodes = new Set(unlockedChapters.value.map(c => c.chapterCode))
  return (store.activeRoom?.chaptersPackage?.questions || []).filter(q => chCodes.has(q.chapterCode))
})

const activeMissionQuestion = computed(() => {
  const qs = visibleQuestions.value
  if (!qs.length) {
    const curCh = unlockedChapters.value.find(c => c.chapterOrder === selectedChapterOrder.value) || unlockedChapters.value[0]
    return curCh ? { prompt: curCh.briefing, index: 1, total: 1 } : { prompt: 'Phân tích tài liệu và tìm ra sự thật vụ án', index: 1, total: 1 }
  }
  const undecidedIdx = qs.findIndex(q => !decisionFor(q.questionCode)?.consensusReached)
  const idx = undecidedIdx >= 0 ? undecidedIdx : qs.length - 1
  return {
    prompt: qs[idx].prompt,
    index: idx + 1,
    total: qs.length
  }
})

const activeDocObject = computed(() =>
  visibleDocuments.value.find(d => d.docCode === openedDocCode.value) || null
)

const activeCharObject = computed(() =>
  characters.value.find(c => c.charCode === openedCharCode.value) || null
)

const isHost = computed(() => store.activeRoom?.hostPlayerKey === store.playerKey)

const teamScore = computed(() => {
  if (store.activeRoom?.confrontation) return store.activeRoom.confrontation.teamScore
  const agreed = (store.activeRoom?.teamDecisions || []).filter(d => d.consensusReached).length
  const penalty = revealedHints.value.length * 100
  return Math.max(0, 1000 + agreed * 50 - penalty)
})

const dutySchedule = computed(() => {
  const room = store.activeRoom
  const summary = room?.caseDetail?.summary
  if (!summary) {
    return {
      clock: '07 : 35',
      dateLabel: 'CA TRỰC ĐIỀU TRA',
      unitLabel: 'TỔ ĐIỀU TRA HÌNH SỰ · CKAT DETECTIVE',
      copyLead: 'Bạn là điều tra viên trực ban.',
      copyNote: 'Cả đêm không có gì — cho đến khi điện thoại bàn reo lên lúc giao ca.'
    }
  }
  if (summary.caseCode === 'CKAT-SA-01') {
    return {
      clock: '07 : 35',
      dateLabel: 'THỨ TƯ · 09/04/2025 · CA GIẢI ÁN CHẶNG ' + (room.currentChapterOrder || 1),
      unitLabel: 'TỔ ĐIỀU TRA HÌNH SỰ · KHU TẬP THỂ THANH HÀ',
      copyLead: 'Bạn là điều tra viên trực ban.',
      copyNote: 'Đêm mưa vừa dứt, ba phòng đọc khóa kín cùng chiếc máy đếm nhịp dừng ở 22:35 vừa được chuyển lên bàn trực.'
    }
  }
  if (summary.caseCode === 'CKAT-VN-01') {
    return {
      clock: '05 : 20',
      dateLabel: 'THỨ BẢY · 12/04/2025 · 15/03 ÂM LỊCH · CA GIẢI ÁN CHẶNG ' + (room.currentChapterOrder || 1),
      unitLabel: 'TỔ ĐIỀU TRA HÌNH SỰ · TỪ ĐƯỜNG LÀNG ĐÔNG NGÀN',
      copyLead: 'Bạn là điều tra viên trực ban sáng sớm Giỗ Tổ.',
      copyNote: 'Khói trầm trong gian Hậu cung gỗ lim khóa kín vừa kịp tản — cụ Trưởng tộc Vũ Đình Khang đã không qua khỏi trước giờ khai lễ.'
    }
  }
  // Extract date/time hints from documents or timeline events when available
  const firstDoc = (room.documents || [])[0]
  const parsedDoc = firstDoc ? parseOfficialDocument(firstDoc) : null
  const docDate = parsedDoc?.meta?.placeDate && !parsedDoc.meta.placeDate.includes('Hư cấu')
    ? parsedDoc.meta.placeDate.toUpperCase()
    : 'NGÀY GIẢI ÁN · HỒ SƠ MỚI TIẾP NHẬN'
  return {
    clock: '07 : 35',
    dateLabel: `${docDate} · CHẶNG ${room.currentChapterOrder || 1}`,
    unitLabel: `HỒ SƠ ${summary.caseCode} · PHÒNG CO-OP ${room.roomCode}`,
    copyLead: 'Bạn là điều tra viên trực ban.',
    copyNote: `Hồ sơ "${summary.title}" vừa được niêm phong chuyển về bàn trực sáng nay.`
  }
})

const solvedQuestionsCount = computed(
  () => visibleQuestions.value.filter(q => decisionFor(q.questionCode)?.consensusReached).length
)

const allUnlockedQuestionsSolved = computed(() =>
  visibleQuestions.value.every(q => decisionFor(q.questionCode)?.consensusReached)
)

const canAdvanceChapter = computed(() => {
  const room = store.activeRoom
  if (!room || room.currentChapterOrder >= chapters.value.length) return false
  return allUnlockedQuestionsSolved.value
})

const canAccessConfrontation = computed(() => {
  const room = store.activeRoom
  if (!room) return false
  if (room.confrontation) return true
  const maxOrder = chapters.value.length || 1
  return room.currentChapterOrder >= maxOrder && allUnlockedQuestionsSolved.value
})

const activeInterrogationQuestion = computed(() => {
  const qs = visibleQuestions.value
  if (!qs.length) return null
  const found = qs.find(q => q.questionCode === activeQuestionCode.value)
  if (found) return found
  return qs.find(q => !decisionFor(q.questionCode)?.consensusReached) || qs[0]
})

const activeInterrogationIndex = computed(() => {
  if (!activeInterrogationQuestion.value) return 0
  return visibleQuestions.value.findIndex(q => q.questionCode === activeInterrogationQuestion.value.questionCode)
})

const callBriefingLines = computed(() => {
  const summary = store.activeRoom?.caseDetail?.summary
  if (!summary) return []
  if (summary.caseCode === 'CKAT-SA-01') {
    return [
      { speaker: 'KHOA', role: 'khoa', text: 'Alô. Thượng úy Khoa đây. Anh chị nghe cho kỹ giùm tôi.' },
      {
        speaker: 'KHOA',
        role: 'khoa',
        text: 'Tôi đang ở khu tập thể Thanh Hà giữa cơn mưa lớn. Hiện trường tầng 4 vừa phát hiện thi thể thứ ba — cách bố trí giống hệt hai vụ đêm mưa trước đó.'
      },
      {
        speaker: 'KHOA',
        role: 'khoa',
        text: 'Bên ngoài cửa khóa trái, bác sĩ trực ban đầu nghĩ là đột tử tim mạch. Nhưng tại hiện trường có mùi hương thảo dược lạ và một chiếc bật lửa xanh nằm sát chân tường.'
      },
      {
        speaker: 'KHOA',
        role: 'khoa',
        text: 'Tôi chưa cho khép hồ sơ. Toàn bộ biên bản, ảnh trích xuất camera và lời khai nhân chứng đã đẩy về bảng ghim của tổ. Đọc kỹ đối chiếu rồi báo ngay cho tôi.'
      },
      { speaker: 'BẠN', role: 'you', text: 'Rõ. Có hồ sơ là tôi đọc ngay.' }
    ]
  }
  if (summary.caseCode === 'CKAT-VN-01') {
    return [
      { speaker: 'KHOA', role: 'khoa', text: 'Alô. Thượng úy Khoa đây. Sáng sớm ngày Giỗ Tổ mà làng Đông Ngàn đã có án mạng rồi.' },
      {
        speaker: 'KHOA',
        role: 'khoa',
        text: 'Tôi đang phong tỏa gian Hậu cung Từ đường họ Vũ. Cụ Vũ Đình Khang — Trưởng tộc giữ giấy tờ đất hương hỏa — tử vong ngay trong phòng gỗ lim cài then kín từ bên trong.'
      },
      {
        speaker: 'KHOA',
        role: 'khoa',
        text: 'Người nhà nghi ngờ chén trà sen của cô con dâu làm thuốc, nhưng tôi phát hiện lư trầm cháy dở có mùi khét lạ và ô giấy dó sau cửa sổ hậu có vết rách bất thường.'
      },
      {
        speaker: 'KHOA',
        role: 'khoa',
        text: 'Họ hàng sắp kéo về làm lễ rất đông, anh chị mở ngay tập hồ sơ khám nghiệm và camera cổng Tam Quan trên bảng ghim để đối chất trước khi chứng cứ bị xóa.'
      },
      { speaker: 'BẠN', role: 'you', text: 'Rõ. Có hồ sơ là tôi đọc ngay.' }
    ]
  }
  const victim = characters.value.find(c => c.roleType === 'VICTIM')
  const firstBriefing = chapters.value[0]?.briefing || ''
  return [
    { speaker: 'KHOA', role: 'khoa', text: 'Alô. Thượng úy Khoa đây. Anh chị nhận ca trực rồi chứ?' },
    {
      speaker: 'KHOA',
      role: 'khoa',
      text: `Tôi đang có mặt tại hiện trường vụ án "${summary.title}" (${summary.caseCode}). ${summary.publicDescription}`
    },
    {
      speaker: 'KHOA',
      role: 'khoa',
      text: victim
        ? `Nạn nhân được xác định là ${victim.name}. ${firstBriefing}`
        : firstBriefing || 'Cấp trên vừa mở hồ sơ điều tra, nhiều chi tiết chưa khớp lời khai ban đầu.'
    },
    {
      speaker: 'KHOA',
      role: 'khoa',
      text: 'Hồ sơ niêm phong tôi đã gửi hết về bảng ghim của tổ. Anh chị bóc niêm phong đọc kỹ từng tờ rồi báo cáo lại tôi ngay.'
    },
    { speaker: 'BẠN', role: 'you', text: 'Rõ. Có hồ sơ là tôi đọc ngay.' }
  ]
})

function ensureDefaultPositions() {
  const pos = { ...cardPositions.value }
  let changed = false

  // Row 1: Character polaroids
  characters.value.forEach((ch, idx) => {
    const id = `CHAR:${ch.charCode}`
    if (!pos[id]) {
      pos[id] = { x: 180 + idx * 130, y: 70 }
      changed = true
    }
  })

  // Rows below grouped by docType folder order
  let rowY = 250
  folderGroups.value.forEach(group => {
    group.docs.forEach((d, i) => {
      const id = `DOC:${d.docCode}`
      if (!pos[id]) {
        const col = i % 6
        const extraRow = Math.floor(i / 6)
        pos[id] = { x: 180 + col * 142, y: rowY + extraRow * 165 }
        changed = true
      }
    })
    rowY += 170 * Math.max(1, Math.ceil(group.docs.length / 6))
  })

  if (changed) {
    cardPositions.value = pos
    saveRoomUiState()
  }
}

function tidyBoardLayout() {
  const pos = {}
  characters.value.forEach((ch, idx) => {
    pos[`CHAR:${ch.charCode}`] = { x: 180 + idx * 130, y: 70 }
  })
  let rowY = 250
  folderGroups.value.forEach(group => {
    group.docs.forEach((d, i) => {
      const col = i % 6
      const extraRow = Math.floor(i / 6)
      pos[`DOC:${d.docCode}`] = { x: 180 + col * 142, y: rowY + extraRow * 165 }
    })
    rowY += 170 * Math.max(1, Math.ceil(group.docs.length / 6))
  })
  cardPositions.value = pos
  saveRoomUiState()
  resetBoardView()
  showToast('Đã sắp xếp gọn lại toàn bộ bảng ghim.')
}

function resetBoardView() {
  zoom.value = 0.85
  pan.x = 60
  pan.y = 40
}

function unsealFolder(group) {
  if (!unsealedFolders.value.includes(group.key)) {
    unsealedFolders.value = [...unsealedFolders.value, group.key]
    ensureDefaultPositions()
    saveRoomUiState()
    audio.playSfx('folder_unseal')
    showToast(`Đã bóc ${group.title}: ${group.docs.length} tài liệu.`)
  }
}

function openDocumentModal(doc) {
  openedDocCode.value = doc.docCode
  audio.playSfx('doc_open')
  if (!viewedDocs.value.includes(doc.docCode)) {
    viewedDocs.value = [...viewedDocs.value, doc.docCode]
    saveRoomUiState()
  }
}

function closeDocumentModal() {
  openedDocCode.value = null
  audio.playSfx('doc_close')
}

// Card Dragging & Clicking
function onCardPointerDown(e, cardId, width) {
  if (e.target.closest('.ckat-pushpin')) return
  e.stopPropagation()
  const pos = cardPositions.value[cardId] || { x: 200, y: 120 }
  draggingCard.value = {
    cardId,
    width,
    startClientX: e.clientX,
    startClientY: e.clientY,
    origX: pos.x,
    origY: pos.y,
    moved: false
  }
}

function onBoardPointerDown(e) {
  if (e.target.closest('.ckat-pin-card') || e.target.closest('.ckat-sealed-tray') || e.target.closest('.ckat-zoom-bar') || e.target.closest('.ckat-submit-cta')) {
    return
  }
  if (connectingFrom.value) {
    connectingFrom.value = null
  }
  draggingBoard.value = true
  boardDragStart.x = e.clientX
  boardDragStart.y = e.clientY
  boardDragStart.panX = pan.x
  boardDragStart.panY = pan.y
}

function onWindowPointerMove(e) {
  if (draggingCard.value) {
    const dx = e.clientX - draggingCard.value.startClientX
    const dy = e.clientY - draggingCard.value.startClientY
    if (Math.abs(dx) > 5 || Math.abs(dy) > 5) {
      draggingCard.value.moved = true
    }
    if (draggingCard.value.moved) {
      cardPositions.value = {
        ...cardPositions.value,
        [draggingCard.value.cardId]: {
          x: Math.max(20, Math.round(draggingCard.value.origX + dx / zoom.value)),
          y: Math.max(20, Math.round(draggingCard.value.origY + dy / zoom.value))
        }
      }
    }
    return
  }
  if (draggingBoard.value) {
    pan.x = boardDragStart.panX + (e.clientX - boardDragStart.x)
    pan.y = boardDragStart.panY + (e.clientY - boardDragStart.y)
  }
}

function onWindowPointerUp() {
  if (draggingCard.value) {
    const dc = draggingCard.value
    draggingCard.value = null
    if (dc.moved) {
      saveRoomUiState()
      audio.playSfx('evidence_pin')
    } else {
      if (dc.cardId.startsWith('DOC:')) {
        const doc = visibleDocuments.value.find(d => `DOC:${d.docCode}` === dc.cardId)
        if (doc) openDocumentModal(doc)
      } else if (dc.cardId.startsWith('CHAR:')) {
        openedCharCode.value = dc.cardId.slice(5)
        audio.playSfx('modal_open')
      }
    }
  }
  draggingBoard.value = false
}

function onBoardWheel(e) {
  const delta = e.deltaY < 0 ? 0.08 : -0.08
  const next = Math.min(1.5, Math.max(0.45, Math.round((zoom.value + delta) * 100) / 100))
  zoom.value = next
}

function adjustZoom(delta) {
  zoom.value = Math.min(1.5, Math.max(0.45, Math.round((zoom.value + delta) * 100) / 100))
}

// Pushpin Red String Linking
function onPushpinClick(e, cardId) {
  e.stopPropagation()
  if (!connectingFrom.value) {
    connectingFrom.value = cardId
    showToast('Đang chọn đinh ghim nguồn — bấm vào đinh ghim khác để nối chỉ đỏ.')
    return
  }
  if (connectingFrom.value === cardId) {
    connectingFrom.value = null
    return
  }
  const from = connectingFrom.value
  const to = cardId
  const exists = redStrings.value.some(
    s => (s.from === from && s.to === to) || (s.from === to && s.to === from)
  )
  if (!exists) {
    redStrings.value = [...redStrings.value, { id: `${from}__${to}`, from, to }]
    saveRoomUiState()
    audio.playSfx('string_link')
    showToast('Đã nối dây chỉ đỏ giữa 2 manh mối.')
  }
  connectingFrom.value = null
}

function removeRedString(id) {
  redStrings.value = redStrings.value.filter(s => s.id !== id)
  saveRoomUiState()
  audio.playSfx('ui_click')
}

function pinPoint(cardId) {
  const pos = cardPositions.value[cardId] || { x: 200, y: 120 }
  const halfW = cardId.startsWith('CHAR:') ? 54 : 61
  return { x: pos.x + halfW, y: pos.y }
}

const renderedStrings = computed(() => {
  const visibleDocIds = new Set(visibleBoardDocs.value.map(d => `DOC:${d.docCode}`))
  const visibleCharIds = new Set(characters.value.map(c => `CHAR:${c.charCode}`))
  const isShown = id => visibleDocIds.has(id) || visibleCharIds.has(id)

  return redStrings.value
    .filter(s => isShown(s.from) && isShown(s.to))
    .map(s => {
      const a = pinPoint(s.from)
      const b = pinPoint(s.to)
      const cx = (a.x + b.x) / 2
      const sag = Math.min(55, Math.hypot(b.x - a.x, b.y - a.y) * 0.16)
      const cy = (a.y + b.y) / 2 + sag
      return {
        id: s.id,
        d: `M ${a.x} ${a.y} Q ${cx} ${cy} ${b.x} ${b.y}`
      }
    })
})

function charInitials(name) {
  if (!name) return '?'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[parts.length - 2][0] + parts[parts.length - 1][0]).toUpperCase()
}

function roleLabel(roleType) {
  if (roleType === 'VICTIM') return 'NẠN NHÂN'
  if (roleType === 'SUSPECT') return 'NGHI PHẠM'
  if (roleType === 'WITNESS') return 'NHÂN CHỨNG'
  return roleType
}

// Backend room / cooperation actions
async function openRoomForCase(caseId) {
  errMsg.value = ''
  store.setDisplayName(nameInput.value)
  try {
    await store.createRoom(caseId)
  } catch (e) {
    errMsg.value = e.message
  }
}

async function joinByCode() {
  if (!joinCodeInput.value.trim()) return
  errMsg.value = ''
  store.setDisplayName(nameInput.value)
  try {
    await store.joinRoom(joinCodeInput.value)
  } catch (e) {
    errMsg.value = e.message
  }
}

async function submitHighlight() {
  if (!activeDocObject.value) return
  errMsg.value = ''
  try {
    await store.addHighlight({
      docCode: activeDocObject.value.docCode,
      quoteText: hlForm.value.quoteText,
      noteText: hlForm.value.noteText,
      visibility: hlForm.value.visibility,
      color: hlForm.value.color
    })
    hlForm.value.quoteText = ''
    hlForm.value.noteText = ''
    audio.playSfx('doc_highlight')
    showToast('Đã lưu Highlight.')
  } catch (e) {
    errMsg.value = e.message
  }
}

async function submitNote() {
  errMsg.value = ''
  try {
    await store.addTeamNote(noteForm.value)
    noteForm.value = { title: '', content: '', linkedDocCode: '', linkedHypothesisCode: '' }
    audio.playSfx('note_create')
    showToast('Đã đăng ghi chú cho cả đội.')
  } catch (e) {
    errMsg.value = e.message
  }
}

async function proposeOrAgree(q, customAnswer = null) {
  errMsg.value = ''
  const answer = customAnswer !== null ? customAnswer : (decisionInputs.value[q.questionCode] || '')
  if (!answer.trim()) {
    errMsg.value = 'Hãy chọn một phương án trước khi thống nhất.'
    return
  }
  try {
    await store.submitTeamDecision({
      chapterCode: q.chapterCode,
      questionCode: q.questionCode,
      selectedAnswer: answer
    })
    audio.playSfx('submit_conclusion')
    showToast('Đã ghi nhận lựa chọn đồng thuận của đội.')
  } catch (e) {
    errMsg.value = e.message
  }
}

const confrontationAngles = computed(() => {
  const suspect = charByCode(confrontForm.value.accusedCharCode)
  const suspectName = suspect ? suspect.name : 'nghi phạm đã chọn'
  const selectedDocObjs = visibleDocuments.value.filter(d =>
    confrontForm.value.supportingEvidenceCodes.includes(d.docCode)
  )
  const docSummary = selectedDocObjs.length
    ? selectedDocObjs.map(d => `${d.docCode} (${d.title})`).join(', ')
    : 'các biên bản đã đính kèm'
  const caseCode = store.activeRoom?.caseDetail?.summary?.caseCode
  if (caseCode === 'CKAT-SA-01') {
    return [
      {
        id: 'alibi-cctv',
        title: `Bẻ gãy ngoại phạm của ${suspectName} bằng mốc camera & giao thông`,
        desc: `Đặt dữ liệu trích xuất ra vào, nhật ký di chuyển và lịch trình đêm mưa đối chất trực tiếp khiến ${suspectName} không thể chối cãi thời điểm có mặt tại tầng 4.`,
        summaryText: `[Phá ngoại phạm] Dùng dữ liệu camera và nhật ký di chuyển chứng minh ${suspectName} có mặt tại hiện trường trong khung giờ gây án.`
      },
      {
        id: 'physical-lighter',
        title: 'Đối chất vật chứng hiện trường & dấu vết hóa chất / bật lửa xanh',
        desc: `Trình ${docSummary} để buộc ${suspectName} giải thích sự trùng khớp dấu vết vật lý để lại cạnh cả 3 thi thể.`,
        summaryText: `[Vật chứng hiện trường] Viện dẫn ${docSummary} chỉ rõ dấu vết vật lý lặp lại qua 3 đêm mưa gắn trực tiếp với ${suspectName}.`
      },
      {
        id: 'poison-origin',
        title: 'Truy nguyên nguồn chất độc Aconitine & cách thức tiếp cận nạn nhân',
        desc: `Chứng minh quy trình pha chế hoặc tiếp xúc với chất độc tim mạch trong toa giả / đồ uống để khóa chặt đường lùi của nghi phạm.`,
        summaryText: `[Cơ chế gây án] Khẳng định phương thức đầu độc Aconitine qua đồ uống/vật dụng quen thuộc xuất phát từ nguồn của ${suspectName}.`
      },
      {
        id: 'witness-trap',
        title: 'Vạch trần lời khai quanh co & động cơ trả thù liên hoàn',
        desc: `Đặt chéo biên bản ghi lời khai của nhân chứng với phản ứng mâu thuẫn của ${suspectName} để buộc đối tượng thừa nhận động cơ.`,
        summaryText: `[Mâu thuẫn lời khai] Đối chiếu lời khai nhân chứng và mối liên hệ chung giữa 3 nạn nhân khiến ${suspectName} phải nhận tội.`
      }
    ]
  }

  if (caseCode === 'CKAT-VN-01') {
    return [
      {
        id: 'vn-alibi-cam',
        title: `Bẻ gãy ngoại phạm "ngồi bên nhà ngang" của ${suspectName}`,
        desc: `Đặt trích xuất CAM-01 lúc 21:54 ở hiên sau Hậu cung và lời khai bà Mơ / Thu Hà đối chất trực tiếp với ${suspectName}.`,
        summaryText: `[Phá ngoại phạm] Dùng CAM-01 lúc 21:54 và lời khai nhân chứng bác bỏ ngoại phạm của ${suspectName}.`
      },
      {
        id: 'vn-locked-room',
        title: 'Lật tẩy thủ thuật khóa kín cửa sổ hậu bằng dây gai & lỗ giấy dó',
        desc: `Trình ${docSummary} và dấu vân tay ngay lỗ giấy dó 3mm cùng cuộn dây gai để phá vỡ vỏ bọc "tự sát / phòng khóa kín".`,
        summaryText: `[Phá màn kịch phòng kín] Viện dẫn ${docSummary} chỉ rõ thủ thuật luồn dây gai gạt then cửa sổ hậu từ bên ngoài.`
      },
      {
        id: 'vn-co-incense',
        title: 'Bóc tách vai trò trà sen an thần & viên nén khí CO trong lư trầm',
        desc: `Chỉ rõ trà tâm sen chỉ gây ngủ nhẹ, nguyên nhân tử vong thật là khí CO đậm đặc từ phụ gia hóa chất trộn vào lư trầm trong phòng đóng kín.`,
        summaryText: `[Cơ chế tử vong] Khẳng định ${suspectName} lợi dụng trà an thần rồi đốt phụ gia sinh khí CO trong lư trầm Hậu cung.`
      },
      {
        id: 'vn-motive-land',
        title: 'Chốt động cơ đòi đất hương hỏa & khoản cọc 1,8 tỷ trước sáng Giỗ Tổ',
        desc: `Đưa hợp đồng chuyển nhượng, tờ ủy quyền bị từ chối và tin nhắn Zalo ép bàn giao mặt bằng sáng Giỗ Tổ để buộc ${suspectName} nhận tội.`,
        summaryText: `[Động cơ tài chính] Trình hợp đồng cọc 1,8 tỷ và tin nhắn đòi quyền Trưởng tộc khiến ${suspectName} hết đường chối cãi.`
      }
    ]
  }

  return [
    {
      id: 'alibi-break',
      title: `Đối chất mốc thời gian & phá vỡ lời khai ngoại phạm của ${suspectName}`,
      desc: suspect?.alibiSummary
        ? `Dùng ${docSummary} đối chiếu trực tiếp với lời khai "${suspect.alibiSummary}" để chỉ ra khoảng trống thời gian không thể giải thích.`
        : `Dùng mốc thời gian trong ${docSummary} chứng minh ${suspectName} có đủ điều kiện tiếp cận hiện trường.`,
      summaryText: `[Phá ngoại phạm] Đối chiếu mốc thời gian qua ${docSummary} để bác bỏ ngoại phạm của ${suspectName}.`
    },
    {
      id: 'evidence-link',
      title: 'Trình vật chứng trực tiếp & kết quả giám định hiện trường',
      desc: `Đưa ra ${docSummary} làm bằng chứng vật lý buộc ${suspectName} giải thích nguồn gốc dấu vết liên quan.`,
      summaryText: `[Vật chứng trực tiếp] Trình ${docSummary} chứng minh dấu vết hiện trường thuộc về ${suspectName}.`
    },
    {
      id: 'witness-contradiction',
      title: 'Ép cung bằng mâu thuẫn giữa lời khai & dữ liệu đối soát',
      desc: `Chất vấn ${suspectName} về điểm bất nhất giữa lời khai cá nhân với lời khai nhân chứng và dữ liệu điện tử/tài chính.`,
      summaryText: `[Vạch trần mâu thuẫn] Chỉ ra điểm bất nhất trong lời khai khiến ${suspectName} không thể tiếp tục che giấu.`
    },
    {
      id: 'motive-closure',
      title: 'Chốt động cơ gây án & vai trò chủ mưu trong chuỗi sự việc',
      desc: `Tổng hợp động cơ xung đột và lợi ích trực tiếp để buộc ${suspectName} thừa nhận toàn bộ trách nhiệm.`,
      summaryText: `[Chốt động cơ] Chứng minh động cơ và vai trò chủ mưu của ${suspectName} dựa trên ${docSummary}.`
    }
  ]
})

function buildReasoningFromAngles(angleIds) {
  const map = new Map(confrontationAngles.value.map(a => [a.id, a.summaryText]))
  const chosenLines = angleIds.map(id => map.get(id)).filter(Boolean)
  const suspect = charByCode(confrontForm.value.accusedCharCode)
  const docCodes = confrontForm.value.supportingEvidenceCodes.join(', ') || 'Chưa đính kèm tài liệu'
  if (!chosenLines.length) return ''
  return `${chosenLines.join(' ')} (Đối tượng bị buộc tội: ${suspect?.name || confrontForm.value.accusedCharCode}; Bằng chứng trình bày: ${docCodes})`
}

function toggleConfrontAngle(angleId) {
  audio.playSfx('ui_click')
  const cur = selectedConfrontAngles.value
  selectedConfrontAngles.value = cur.includes(angleId)
    ? cur.filter(id => id !== angleId)
    : [...cur, angleId]
  confrontForm.value.reasoningSummary = buildReasoningFromAngles(selectedConfrontAngles.value)
}

watch(
  [() => confrontForm.value.accusedCharCode, () => confrontForm.value.supportingEvidenceCodes.join(',')],
  () => {
    if (selectedConfrontAngles.value.length) {
      confrontForm.value.reasoningSummary = buildReasoningFromAngles(selectedConfrontAngles.value)
    }
  }
)

async function commitConfrontation() {
  errMsg.value = ''
  if (!selectedConfrontAngles.value.length) {
    errMsg.value = 'Hãy chọn ít nhất 1 tình huống lập luận bằng chứng để buộc nghi phạm nhận tội.'
    return
  }
  confrontForm.value.reasoningSummary = buildReasoningFromAngles(selectedConfrontAngles.value)
  try {
    const res = await store.submitConfrontation(confrontForm.value)
    audio.playSfx('verdict_reveal')
    showToast(`Kết thúc điều tra: ${res.endingTitle} (Điểm đội: ${res.teamScore}/100)`)
  } catch (e) {
    errMsg.value = e.message
  }
}

async function handleAdvanceChapter() {
  errMsg.value = ''
  if (!canAdvanceChapter.value) {
    const msg = 'Cần thống nhất hết nhiệm vụ ở chặng hiện tại trước khi mở chặng tiếp theo.'
    errMsg.value = msg
    showToast(msg)
    return
  }
  try {
    await store.advanceChapter()
    selectedChapterOrder.value = store.activeRoom.currentChapterOrder
    audio.playSfx('chapter_complete')
    showToast(`Đã mở Chặng ${store.activeRoom.currentChapterOrder}. Hãy kiểm tra hồ sơ chưa mở!`)
  } catch (e) {
    errMsg.value = e.message
  }
}

function decisionFor(qCode) {
  return (store.activeRoom?.teamDecisions || []).find(d => d.questionCode === qCode) || null
}

function parseOptions(optionsJson) {
  if (!optionsJson) return []
  try {
    const parsed = JSON.parse(optionsJson)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

function optionLetter(idx) {
  return String.fromCharCode(65 + idx)
}

function openSubmitOverlay() {
  audio.playSfx('modal_open')
  activeDrawer.value = 'submit'
  submitSubTab.value = store.activeRoom?.confrontation ? 'confront' : 'questions'
  const q = activeInterrogationQuestion.value
  if (q) {
    activeQuestionCode.value = q.questionCode
    const existing = decisionFor(q.questionCode)
    if (existing && !decisionInputs.value[q.questionCode]) {
      decisionInputs.value[q.questionCode] = existing.selectedAnswer
    }
    hintExpanded.value = revealedHints.value.includes(q.questionCode)
  }
}

function switchSubmitSubTab(tab) {
  if (tab === 'confront' && !canAccessConfrontation.value) {
    const msg = 'Cần hoàn thành toàn bộ các chặng và chốt đủ nhiệm vụ trước khi mở Kết án & Đối chất.'
    errMsg.value = msg
    showToast(msg)
    return
  }
  audio.playSfx('tab_switch')
  submitSubTab.value = tab
}

function selectMissionQuestion(q) {
  audio.playSfx('tab_switch')
  activeQuestionCode.value = q.questionCode
  const existing = decisionFor(q.questionCode)
  if (existing && !decisionInputs.value[q.questionCode]) {
    decisionInputs.value[q.questionCode] = existing.selectedAnswer
  }
  hintExpanded.value = revealedHints.value.includes(q.questionCode)
}

function selectChoiceOption(q, opt) {
  audio.playSfx('ui_click')
  decisionInputs.value = {
    ...decisionInputs.value,
    [q.questionCode]: opt
  }
}

async function submitActiveQuestion(q) {
  const existing = decisionFor(q.questionCode)
  const chosen = decisionInputs.value[q.questionCode] || existing?.selectedAnswer || ''
  if (!chosen.trim()) {
    errMsg.value = 'Hãy chọn hoặc nhập một phương án trước khi gửi Thượng úy Khoa.'
    return
  }
  await proposeOrAgree(q, chosen)
}

function toggleHintForActiveQ(q) {
  if (!q) return
  if (!revealedHints.value.includes(q.questionCode)) {
    revealedHints.value = [...revealedHints.value, q.questionCode]
    saveRoomUiState()
    audio.playSfx('clue_reveal')
    showToast('Đã mở manh mối nghiệp vụ (-100 điểm hồ sơ).')
  } else {
    audio.playSfx('ui_click')
  }
  hintExpanded.value = !hintExpanded.value
}

function hintTextForQuestion(q) {
  if (!q) return ''
  const ch = chapters.value.find(c => c.chapterCode === q.chapterCode)
  const chapterDocCodes = (store.activeRoom?.chaptersPackage?.chapterDocuments || [])
    .filter(cd => cd.chapterCode === q.chapterCode)
    .map(cd => cd.docCode)
  const relatedDocs = visibleDocuments.value
    .filter(d => !chapterDocCodes.length || chapterDocCodes.includes(d.docCode))
    .slice(0, 3)
    .map(d => `${d.docCode} (${d.title})`)
    .join(', ')
  const chBrief = ch?.briefing ? `Ghi chú chặng ${ch.chapterOrder}: ${ch.briefing} ` : ''
  return `${chBrief}Đối chiếu kỹ các tài liệu: ${relatedDocs || 'toàn bộ hồ sơ đã bóc niêm phong trên bảng ghim'}, đặc biệt chú ý mốc thời gian, vật chứng lạ và sự mâu thuẫn trong lời khai.`
}

function openDocFromInterrogation(docCode) {
  const doc = visibleDocuments.value.find(d => d.docCode === docCode)
  if (doc) openDocumentModal(doc)
}

function toggleEvidenceCode(docCode) {
  const cur = confrontForm.value.supportingEvidenceCodes || []
  confrontForm.value.supportingEvidenceCodes = cur.includes(docCode)
    ? cur.filter(c => c !== docCode)
    : [...cur, docCode]
}

function toggleAccompliceCode(charCode) {
  if (!charCode || charCode === confrontForm.value.accusedCharCode) return
  const parts = (confrontForm.value.accompliceCharCodes || '')
    .split(',')
    .map(s => s.trim())
    .filter(Boolean)
  const next = parts.includes(charCode)
    ? parts.filter(c => c !== charCode)
    : [...parts, charCode]
  confrontForm.value.accompliceCharCodes = next.join(', ')
}

function accompliceList() {
  return (confrontForm.value.accompliceCharCodes || '')
    .split(',')
    .map(s => s.trim())
    .filter(Boolean)
}

function charByCode(charCode) {
  return characters.value.find(c => c.charCode === charCode) || null
}

function playerNameByKey(pKey) {
  return store.activeRoom?.players?.find(p => p.playerKey === pKey)?.displayName || pKey
}
</script>

<template>
  <div
    class="ckat-studio"
    style="min-height: 700px;"
    @pointermove="onWindowPointerMove"
    @pointerup="onWindowPointerUp"
  >
    <!-- LOBBY: PUBLISHED CASES & JOIN BY CODE -->
    <template v-if="!store.activeRoom">
      <header class="ckat-header">
        <div class="ckat-brand">
          <div class="ckat-crest">🕵</div>
          <div>
            <h3>CkaT Detective — Phòng Điều Tra Co-op</h3>
            <small>Mở ca trực cùng bạn bè · Bảng ghim manh mối · Thống nhất kết luận đội</small>
          </div>
        </div>

        <div class="d-flex align-items-center gap-2 flex-wrap">
          <input v-model="nameInput" class="ckat-input" style="width:160px;" placeholder="Tên điều tra viên" @change="store.setDisplayName(nameInput); audio.playSfx('ui_click')">
          <button class="ckat-btn" @click="audioSettingsOpen = true; audio.playSfx('modal_open')">
            {{ audio.settings.value.muted ? '🔇 Âm thanh: Tắt' : '🔊 Âm thanh' }}
          </button>
          <button class="ckat-btn" :disabled="store.loading" @click="audio.playSfx('ui_click'); store.fetchPublishedCases()">↻ Làm mới</button>
        </div>
      </header>

      <main class="ckat-main">
        <div v-if="errMsg || store.error" class="ckat-alert error">{{ errMsg || store.error }}</div>

        <div class="ckat-card mb-3">
          <div class="row g-2 align-items-center">
            <div class="col-12 col-md-5">
              <b>Tham gia phòng điều tra bằng mã phòng</b>
              <div style="font-size:12px;color:var(--ckat-muted);">Nhập mã 6 ký tự từ bạn bè để vào chung bảng ghim và thảo luận qua Discord.</div>
            </div>
            <div class="col-8 col-md-5">
              <input v-model="joinCodeInput" class="ckat-input" placeholder="Nhập Room Code (vd: X7K9P2)" @keyup.enter="joinByCode">
            </div>
            <div class="col-4 col-md-2">
              <button class="ckat-btn ckat-btn-crimson w-100" @click="joinByCode">Vào phòng</button>
            </div>
          </div>
        </div>

        <div v-if="store.loading && !store.publishedCases.length" class="ckat-empty">Đang tải danh sách vụ án đã phát hành...</div>
        <div v-else-if="!store.publishedCases.length" class="ckat-empty">
          Chưa có vụ án nào được phát hành. Quản trị viên cần duyệt và phát hành vụ án trong Case Studio.
        </div>
        <div v-else class="row g-3">
          <div v-for="c in store.publishedCases" :key="c.id" class="col-12 col-md-6 col-lg-4">
            <div class="ckat-card h-100 d-flex flex-column justify-content-between gap-3">
              <div>
                <div class="d-flex justify-content-between align-items-center mb-2">
                  <code>{{ c.caseCode }}</code>
                  <span class="ckat-badge crimson">{{ c.difficulty }}</span>
                </div>
                <h5 class="mb-2">{{ c.title }}</h5>
                <p style="color:var(--ckat-muted);font-size:13px;">{{ c.publicDescription }}</p>
              </div>
              <div>
                <div class="d-flex justify-content-between mb-2" style="font-size:12px;color:var(--ckat-muted);">
                  <span>{{ c.chapterCount }} chặng · {{ c.suspectCount }} nghi phạm</span>
                  <span>v{{ c.versionNumber }}</span>
                </div>
                <button class="ckat-btn ckat-btn-crimson w-100" @click="openRoomForCase(c.id)">＋ Vào ca điều tra</button>
              </div>
            </div>
          </div>
        </div>
      </main>
    </template>

    <!-- SCENE 1: DUTY DESK INTRO ("VÀO CA TRỰC") -->
    <section
      v-else-if="introStep === 'duty'"
      class="ckat-intro-screen"
      style="background-image: url('/detective-duty-desk.jpg');"
    >
      <div class="ckat-intro-scrim"></div>

      <div class="ckat-intro-topbar">
        <button class="ckat-btn" @click="audio.playSfx('ui_click'); store.leaveRoom()">← Rời phòng</button>
        <div class="d-flex align-items-center gap-2">
          <div class="ckat-call-vol">
            <button class="ckat-btn" style="padding:2px 8px;border:none;background:transparent;" @click="audio.toggleMute(); audio.playSfx('ui_click')">
              {{ audio.settings.value.muted ? 'ÂM THANH: TẮT' : 'ÂM THANH: BẬT' }}
            </button>
            <input
              type="range"
              min="0"
              max="1"
              step="0.05"
              class="ckat-call-slider"
              :value="audio.settings.value.masterVolume"
              @input="audio.updateSetting({ masterVolume: parseFloat($event.target.value), muted: false })"
            >
            <button class="ckat-btn" style="padding:2px 6px;border:none;background:transparent;" title="Cài đặt âm thanh chi tiết" @click="audioSettingsOpen = true; audio.playSfx('modal_open')">⚙</button>
          </div>
          <button class="ckat-btn" @click="enterCorkboard">BỎ QUA →</button>
        </div>
      </div>

      <div class="ckat-intro-content">
        <div class="ckat-intro-clock">{{ dutySchedule.clock }}</div>
        <div class="ckat-intro-sub">
          {{ dutySchedule.dateLabel }}<br>
          {{ dutySchedule.unitLabel }} · PHÒNG {{ store.activeRoom.roomCode }}
        </div>
        <div class="ckat-intro-copy">
          {{ dutySchedule.copyLead }}<br>
          <strong>{{ store.activeRoom.caseDetail.summary.title }}</strong><br>
          {{ dutySchedule.copyNote }}
        </div>
        <button class="ckat-duty-btn" @click="startDutyCall">VÀO CA TRỰC</button>
      </div>

      <div class="ckat-intro-footer d-flex justify-content-between flex-wrap gap-2">
        <span>🎧 NÊN ĐEO TAI NGHE · THẢO LUẬN CÙNG ĐỘI QUA DISCORD</span>
        <span>ĐỒNG ĐỘI TRONG PHÒNG ({{ store.activeRoom.players.length }}): {{ store.activeRoom.players.map(p => p.displayName).join(', ') }}</span>
      </div>
    </section>

    <!-- SCENE 1B: INCOMING BRIEFING CALL ("CUỘC GỌI") -->
    <section
      v-else-if="introStep === 'call'"
      class="ckat-call-screen"
      style="background-image: url('/detective-duty-desk.jpg');"
    >
      <div class="ckat-call-scrim"></div>

      <div class="ckat-intro-topbar">
        <button class="ckat-btn" @click="audio.playSfx('ui_click'); introStep = 'duty'">← Quay lại bàn trực</button>
        <div class="d-flex align-items-center gap-2">
          <div class="ckat-call-vol">
            <button class="ckat-btn" style="padding:2px 8px;border:none;background:transparent;" @click="audio.toggleMute(); if (!audio.settings.value.muted) audio.playSfx('phone_ring')">
              {{ audio.settings.value.muted ? 'ÂM THANH: TẮT' : 'ÂM THANH: BẬT' }}
            </button>
            <input
              type="range"
              min="0"
              max="1"
              step="0.05"
              class="ckat-call-slider"
              :value="audio.settings.value.masterVolume"
              @input="audio.updateSetting({ masterVolume: parseFloat($event.target.value), muted: false })"
            >
            <button class="ckat-btn" style="padding:2px 6px;border:none;background:transparent;" title="Cài đặt âm thanh chi tiết" @click="audioSettingsOpen = true; audio.playSfx('modal_open')">⚙</button>
          </div>
          <button class="ckat-btn" @click="enterCorkboard">BỎ QUA</button>
        </div>
      </div>

      <div class="ckat-call-stage">
        <div class="ckat-call-header">
          <span class="ckat-call-pulse"></span>
          <span>CUỘC GỌI · {{ dutySchedule.clock.replace(/\s+/g, '') }} · {{ dutySchedule.dateLabel }}</span>
          <div class="ckat-call-eq" aria-hidden="true">
            <span></span><span></span><span></span><span></span>
          </div>
        </div>

        <div class="ckat-call-lines">
          <div
            v-for="(line, idx) in callBriefingLines"
            :key="idx"
            class="ckat-call-line"
            :style="{ animationDelay: `${idx * 0.14}s` }"
          >
            <div class="ckat-call-speaker" :class="line.role">{{ line.speaker }}</div>
            <p class="ckat-call-text">{{ line.text }}</p>
          </div>
        </div>

        <div class="ckat-call-actions">
          <button class="ckat-duty-btn" @click="enterCorkboard">MỞ HỒ SƠ</button>
        </div>
      </div>

      <div class="ckat-intro-footer d-flex justify-content-between flex-wrap gap-2">
        <span>📞 TỪ HIỆN TRƯỜNG: THƯỢNG ÚY TRẦN MINH KHOA · HỒ SƠ {{ store.activeRoom.caseDetail.summary.caseCode }}</span>
        <span>PHÒNG {{ store.activeRoom.roomCode }} · {{ store.activeRoom.players.length }} ĐIỀU TRA VIÊN</span>
      </div>
    </section>

    <!-- SCENE 2: INTERACTIVE CORKBOARD INVESTIGATION TABLE -->
    <section v-else class="ckat-board-shell">
      <!-- Top Bar -->
      <header class="ckat-board-topbar">
        <div>
          <div class="ckat-board-title-eyebrow">
            CKAT DETECTIVE · HỒ SƠ VỤ ÁN {{ store.activeRoom.caseDetail.summary.caseCode }} · ROOM: <strong>{{ store.activeRoom.roomCode }}</strong>
          </div>
          <h2 class="ckat-board-title">{{ store.activeRoom.caseDetail.summary.title }}</h2>
        </div>

        <div class="d-flex align-items-center gap-2 flex-wrap">
          <div class="ckat-score-box">
            ĐIỂM ĐỘI<strong>{{ teamScore }}</strong>
          </div>
          <button class="ckat-btn" title="Cài đặt âm thanh" @click="audioSettingsOpen = true; audio.playSfx('modal_open')">
            {{ audio.settings.value.muted ? '🔇' : '🔊' }}
          </button>
          <button class="ckat-btn" @click="audio.playSfx(activeDrawer === 'boardInfo' ? 'modal_close' : 'modal_open'); activeDrawer = activeDrawer === 'boardInfo' ? '' : 'boardInfo'">
            🕸 Nghi phạm & Giả thuyết
          </button>
          <button class="ckat-btn" @click="audio.playSfx(activeDrawer === 'teamNotes' ? 'modal_close' : 'modal_open'); activeDrawer = activeDrawer === 'teamNotes' ? '' : 'teamNotes'">
            💬 Ghi chú đội ({{ store.activeRoom.teamNotes.length }})
          </button>
          <button class="ckat-btn" title="Cài đặt phòng" @click="audio.playSfx(activeDrawer === 'settings' ? 'modal_close' : 'modal_open'); activeDrawer = activeDrawer === 'settings' ? '' : 'settings'">
            ⚙
          </button>
        </div>
      </header>

      <!-- Chapter Strip -->
      <div class="ckat-chapter-strip">
        <button
          v-for="ch in chapters"
          :key="ch.chapterCode"
          class="ckat-chapter-tab"
          :class="{
            unlocked: ch.chapterOrder <= store.activeRoom.currentChapterOrder,
            active: selectedChapterOrder === ch.chapterOrder
          }"
          @click="ch.chapterOrder <= store.activeRoom.currentChapterOrder ? (selectedChapterOrder = ch.chapterOrder) : showToast('Chặng này chưa mở — Host có thể mở chặng tiếp theo ở mục Gửi kết quả.')"
        >
          CHẶNG {{ ch.chapterOrder }} · {{ ch.title }}
          <span v-if="ch.chapterOrder > store.activeRoom.currentChapterOrder">🔒</span>
        </button>
      </div>

      <!-- Mission Strip -->
      <div class="ckat-mission-strip">
        <div>
          <div class="d-flex align-items-center gap-2">
            <span class="ckat-mission-tag">LỆNH GIAO · NHIỆM VỤ {{ activeMissionQuestion.index }}/{{ activeMissionQuestion.total }}</span>
            <span class="ckat-badge crimson" style="font-size:9px;padding:1px 6px;">MỚI</span>
          </div>
          <div class="ckat-mission-prompt">{{ activeMissionQuestion.prompt }}</div>
        </div>

        <div class="ckat-mission-metrics">
          <span>HỒ SƠ ĐÃ XEM <strong>{{ viewedDocs.length }} / {{ visibleDocuments.length }}</strong></span>
          <span>CHỜ BÓC NIÊM PHONG <strong>{{ sealedFolderGroups.length }}</strong></span>
          <span>ĐỒNG ĐỘI <strong>{{ store.activeRoom.players.length }}</strong></span>
        </div>
      </div>

      <div v-if="errMsg || store.error" class="ckat-alert error m-2 mb-0">{{ errMsg || store.error }}</div>

      <!-- Corkboard Viewport -->
      <div
        ref="viewportRef"
        class="ckat-cork-viewport"
        @pointerdown="onBoardPointerDown"
        @wheel.prevent="onBoardWheel"
      >
        <div class="ckat-cork-hint">
          Kéo tài liệu để sắp xếp · bấm đinh ghim đỏ để nối dây chỉ đỏ · cuộn chuột để phóng to, kéo nền để di chuyển bàn
        </div>

        <!-- World Container (Pan + Zoom) -->
        <div
          class="ckat-cork-world"
          :style="{ transform: `translate(${pan.x}px, ${pan.y}px) scale(${zoom})` }"
        >
          <!-- Red Strings SVG Overlay -->
          <svg class="ckat-string-layer" viewBox="0 0 2400 1600">
            <g v-for="s in renderedStrings" :key="s.id" style="pointer-events:auto;cursor:pointer;" @click.stop="removeRedString(s.id)">
              <path :d="s.d" fill="none" stroke="rgba(0,0,0,0.3)" stroke-width="4" transform="translate(0,3)" />
              <path :d="s.d" fill="none" stroke="#b91c1c" stroke-width="2.4" stroke-linecap="round" />
              <path :d="s.d" fill="none" stroke="transparent" stroke-width="14" />
            </g>
          </svg>

          <!-- Pinned Character Polaroids -->
          <div
            v-for="ch in characters"
            :key="ch.charCode"
            class="ckat-pin-card"
            :style="{
              left: (cardPositions[`CHAR:${ch.charCode}`]?.x || 180) + 'px',
              top: (cardPositions[`CHAR:${ch.charCode}`]?.y || 70) + 'px'
            }"
            @pointerdown="onCardPointerDown($event, `CHAR:${ch.charCode}`, 108)"
          >
            <div
              class="ckat-pushpin"
              :class="{ connecting: connectingFrom === `CHAR:${ch.charCode}` }"
              title="Bấm đinh ghim để nối dây chỉ đỏ"
              @click="onPushpinClick($event, `CHAR:${ch.charCode}`)"
            ></div>
            <div class="ckat-polaroid">
              <div class="ckat-polaroid-avatar">
                <img v-if="ch.avatarUrl" :src="ch.avatarUrl" :alt="ch.name" class="ckat-polaroid-img">
                <template v-else>
                  <span>{{ charInitials(ch.name) }}</span>
                  <span style="font-size:9px;font-weight:700;color:#4b5563;">{{ ch.charCode }}</span>
                </template>
                <div v-if="ch.roleType === 'VICTIM'" class="ckat-victim-stamp">NẠN NHÂN</div>
              </div>
              <div class="ckat-polaroid-name" :title="ch.name">{{ ch.name }}</div>
            </div>
          </div>

          <!-- Pinned Unsealed Document Sheets -->
          <div
            v-for="doc in visibleBoardDocs"
            :key="doc.docCode"
            class="ckat-pin-card"
            :style="{
              left: (cardPositions[`DOC:${doc.docCode}`]?.x || 200) + 'px',
              top: (cardPositions[`DOC:${doc.docCode}`]?.y || 260) + 'px'
            }"
            @pointerdown="onCardPointerDown($event, `DOC:${doc.docCode}`, 122)"
          >
            <div
              class="ckat-pushpin"
              :class="{ connecting: connectingFrom === `DOC:${doc.docCode}` }"
              title="Bấm đinh ghim để nối dây chỉ đỏ"
              @click="onPushpinClick($event, `DOC:${doc.docCode}`)"
            ></div>
            <div class="ckat-doc-sheet">
              <div v-if="!viewedDocs.includes(doc.docCode)" class="ckat-doc-new-pill">MỚI</div>
              <div>
                <img v-if="doc.assetUrl" :src="doc.assetUrl" :alt="doc.title" class="ckat-doc-thumb">
                <div class="ckat-doc-sheet-type">{{ getDocTypeMeta(doc.docType).short }}</div>
                <div class="ckat-doc-sheet-title">{{ doc.title }}</div>
                <div v-if="!doc.assetUrl" class="ckat-doc-sheet-preview">{{ doc.contentBody }}</div>
              </div>
              <div style="font-size:9px;color:#78716c;margin-top:6px;display:flex;justify-content:space-between;">
                <span>{{ doc.docCode }}</span>
                <span>Mở đọc →</span>
              </div>
            </div>
          </div>
        </div>

        <!-- Right Sealed Folders Drawer ("HỒ SƠ CHƯA MỞ · N") -->
        <aside class="ckat-sealed-tray">
          <div style="font-size:10px;letter-spacing:0.12em;text-transform:uppercase;color:#fde68a;font-weight:700;">
            HỒ SƠ CHƯA MỞ · {{ sealedFolderGroups.length }}
          </div>
          <div style="font-size:11px;color:#a8a29e;">
            {{ sealedFolderGroups.length ? 'Chạm để bóc niêm phong' : 'Đã bóc toàn bộ hồ sơ chặng này' }}
          </div>

          <button
            v-for="g in sealedFolderGroups"
            :key="g.key"
            class="ckat-sealed-folder"
            @click="unsealFolder(g)"
          >
            <div style="font-size:10px;font-weight:700;color:#78350f;">{{ g.hsCode }}</div>
            <div style="font-size:13px;font-weight:800;line-height:1.25;margin-top:2px;padding-right:34px;">
              {{ g.title }}
            </div>
            <div style="font-size:11px;color:#57534e;margin-top:6px;">{{ g.docs.length }} tài liệu</div>
            <div class="ckat-seal-ribbon">NIÊM PHONG</div>
          </button>

          <button
            v-if="!sealedFolderGroups.length && visibleBoardDocs.length"
            class="ckat-btn w-100 mt-2"
            style="font-size:11px;"
            @click="tidyBoardLayout"
          >
            ↺ Xếp gọn tài liệu
          </button>
        </aside>

        <!-- Bottom-left Zoom Controls -->
        <div class="ckat-zoom-bar">
          <button title="Thu nhỏ" @click="adjustZoom(-0.1)">−</button>
          <button title="Đặt lại góc nhìn" @click="resetBoardView">⛶</button>
          <button title="Phóng to" @click="adjustZoom(0.1)">＋</button>
          <span class="ckat-zoom-pct">{{ Math.round(zoom * 100) }}%</span>
        </div>

        <!-- Toast feedback -->
        <div v-if="boardToast" class="ckat-board-toast">{{ boardToast }}</div>

        <!-- Bottom-center Main Crimson CTA -->
        <button class="ckat-submit-cta" @click="openSubmitOverlay">
          {{ store.activeRoom.confrontation ? 'XEM KẾT QUẢ ĐIỀU TRA' : 'GỬI KẾT QUẢ' }}
        </button>
      </div>
    </section>

    <!-- FULL-BLEED CREATIVE INTERROGATION & VERDICT ROOM (GỬI KẾT QUẢ) -->
    <div v-if="activeDrawer === 'submit'" class="ckat-interrogation-room">
      <div class="ckat-interrogation-hud">
        <button class="ckat-back-link" @click="activeDrawer = ''">&lt; Quay lại hồ sơ</button>

        <div class="ckat-room-mode-tabs">
          <button
            class="ckat-room-tab"
            :class="{ active: submitSubTab === 'questions' }"
            @click="switchSubmitSubTab('questions')"
          >
            Nhiệm vụ chặng ({{ solvedQuestionsCount }}/{{ visibleQuestions.length }})
          </button>
          <button
            class="ckat-room-tab"
            :class="{ active: submitSubTab === 'confront', locked: !canAccessConfrontation }"
            :disabled="!canAccessConfrontation"
            :title="canAccessConfrontation ? 'Chuyển sang phòng Kết án & Đối chất cuối cùng' : 'Hoàn thành hết nhiệm vụ các chặng để mở khóa'"
            @click="switchSubmitSubTab('confront')"
          >
            <span v-if="!canAccessConfrontation">🔒 </span>⚖ Kết án &amp; Đối chất
          </button>
          <button
            v-if="isHost && store.activeRoom.currentChapterOrder < chapters.length"
            class="ckat-room-tab ckat-advance-tab"
            :class="{ ready: canAdvanceChapter, locked: !canAdvanceChapter }"
            :disabled="!canAdvanceChapter"
            :title="canAdvanceChapter ? `Mở khóa Chặng ${store.activeRoom.currentChapterOrder + 1}` : 'Thống nhất hết nhiệm vụ chặng hiện tại để mở khóa'"
            @click="handleAdvanceChapter"
          >
            <span v-if="!canAdvanceChapter">🔒 </span>Mở Chặng {{ store.activeRoom.currentChapterOrder + 1 }} →
          </button>
        </div>

        <div class="ckat-score-readout">
          ĐIỂM HỒ SƠ<strong>{{ teamScore }}</strong>
        </div>
      </div>

      <!-- TAB A: CHAPTER MISSIONS (INTERROGATION PROMPT) -->
      <div v-if="submitSubTab === 'questions'" class="ckat-interrogation-center">
        <div v-if="errMsg || store.error" class="ckat-alert error mb-3">{{ errMsg || store.error }}</div>

        <div v-if="!visibleQuestions.length" class="ckat-verdict-dossier text-center">
          <div class="ckat-prompt-eyebrow">CHẶNG HIỆN TẠI KHÔNG CÓ CÂU HỎI BỔ SUNG</div>
          <h3 class="ckat-prompt-headline" style="font-size:28px;">
            {{ canAccessConfrontation ? 'SẴN SÀNG KẾT ÁN &amp; ĐỐI CHẤT CUỐI CÙNG' : 'CHẶNG HIỆN TẠI ĐÃ HOÀN TẤT' }}
          </h3>
          <p class="ckat-prompt-sub">
            {{
              canAccessConfrontation
                ? 'Chuyển sang tab Kết án để chỉ mặt thủ phạm.'
                : 'Trưởng phòng có thể bấm "Mở Chặng tiếp theo" ở thanh trên để tiếp tục điều tra.'
            }}
          </p>
          <button v-if="canAccessConfrontation" class="ckat-send-khoa-btn ready" @click="switchSubmitSubTab('confront')">SANG ĐỐI CHẤT CUỐI CÙNG →</button>
          <button v-else-if="canAdvanceChapter && isHost" class="ckat-send-khoa-btn ready" @click="handleAdvanceChapter">MỞ CHẶNG {{ store.activeRoom.currentChapterOrder + 1 }} →</button>
        </div>

        <template v-else-if="activeInterrogationQuestion">
          <!-- Stepper Pills when there are multiple missions -->
          <div v-if="visibleQuestions.length > 1" class="ckat-mission-pills">
            <button
              v-for="(qItem, qIdx) in visibleQuestions"
              :key="qItem.questionCode"
              class="ckat-mission-pill"
              :class="{
                active: qItem.questionCode === activeInterrogationQuestion.questionCode,
                solved: decisionFor(qItem.questionCode)?.consensusReached
              }"
              @click="selectMissionQuestion(qItem)"
            >
              <span>NV {{ qIdx + 1 }} · {{ qItem.chapterCode }}</span>
              <span v-if="decisionFor(qItem.questionCode)?.consensusReached">✓</span>
              <span v-else-if="decisionFor(qItem.questionCode)">●</span>
            </button>
          </div>

          <div class="ckat-prompt-eyebrow">
            THƯỢNG ÚY KHOA GỬI XUỐNG · NHIỆM VỤ {{ activeInterrogationIndex + 1 }}/{{ visibleQuestions.length }} · {{ activeInterrogationQuestion.questionCode }}
          </div>
          <h2 class="ckat-prompt-headline">{{ activeInterrogationQuestion.prompt }}</h2>
          <div class="ckat-prompt-sub">
            Đối chiếu kết quả giám định, lời khai và dữ liệu hiện trường trên bảng ghim (+{{ activeInterrogationQuestion.maxPoints }} điểm đội).
          </div>

          <!-- Quick reference chips to inspect supporting documents right inside this room -->
          <div v-if="visibleDocuments.length" class="ckat-ref-chips">
            <button
              v-for="doc in visibleDocuments.slice(0, 6)"
              :key="doc.docCode"
              class="ckat-ref-chip"
              title="Mở xem tài liệu đối chiếu"
              @click="openDocFromInterrogation(doc.docCode)"
            >
              📄 {{ doc.docCode }}: {{ doc.title }}
            </button>
          </div>

          <!-- Tactile A/B/C/D Choice Rows -->
          <div v-if="parseOptions(activeInterrogationQuestion.optionsJson).length" class="ckat-choice-list">
            <button
              v-for="(opt, idx) in parseOptions(activeInterrogationQuestion.optionsJson)"
              :key="opt"
              type="button"
              class="ckat-choice-card"
              :class="{
                selected: (decisionInputs[activeInterrogationQuestion.questionCode] || decisionFor(activeInterrogationQuestion.questionCode)?.selectedAnswer) === opt,
                agreed: decisionFor(activeInterrogationQuestion.questionCode)?.consensusReached && decisionFor(activeInterrogationQuestion.questionCode)?.selectedAnswer === opt
              }"
              @click="selectChoiceOption(activeInterrogationQuestion, opt)"
            >
              <span class="ckat-choice-letter">{{ optionLetter(idx) }}</span>
              <span class="ckat-choice-text">{{ opt }}</span>
              <span
                v-if="decisionFor(activeInterrogationQuestion.questionCode)?.selectedAnswer === opt"
                class="ckat-choice-team-pill"
              >
                {{
                  decisionFor(activeInterrogationQuestion.questionCode).consensusReached
                    ? '✓ ĐÃ CHỐT'
                    : `ĐỀ XUẤT (${decisionFor(activeInterrogationQuestion.questionCode).approvedPlayerKeys.length}/${store.activeRoom.players.length})`
                }}
              </span>
            </button>
          </div>
          <div v-else class="ckat-choice-list">
            <input
              v-model="decisionInputs[activeInterrogationQuestion.questionCode]"
              class="ckat-input"
              style="padding:14px 16px;font-size:15px;background:rgba(29,23,18,0.92);border-color:#4b3c31;"
              placeholder="Nhập kết luận ngắn gọn để gửi Thượng úy Khoa..."
            >
          </div>

          <!-- Consensus status box -->
          <div v-if="decisionFor(activeInterrogationQuestion.questionCode)" class="ckat-consensus-panel">
            <div>
              <span style="color:#a89f94;">Đề xuất hiện tại:</span>
              <strong class="ms-1" style="color:#fef3c7;">{{ decisionFor(activeInterrogationQuestion.questionCode).selectedAnswer }}</strong>
              <div style="font-size:11px;color:#9ca3af;margin-top:2px;">
                Đã đồng ý: {{ decisionFor(activeInterrogationQuestion.questionCode).approvedPlayerKeys.map(playerNameByKey).join(', ') }}
              </div>
            </div>
            <div class="d-flex align-items-center gap-2">
              <span
                class="ckat-badge"
                :class="decisionFor(activeInterrogationQuestion.questionCode).consensusReached ? 'emerald' : 'amber'"
              >
                {{ decisionFor(activeInterrogationQuestion.questionCode).consensusReached ? 'ĐÃ THỐNG NHẤT' : 'CHỜ ĐỒNG Ý ĐỘI' }}
              </span>
              <button
                v-if="!decisionFor(activeInterrogationQuestion.questionCode).approvedPlayerKeys.includes(store.playerKey)"
                type="button"
                class="ckat-btn ckat-btn-crimson"
                @click="proposeOrAgree(activeInterrogationQuestion, decisionFor(activeInterrogationQuestion.questionCode).selectedAnswer)"
              >
                ✓ Đồng ý phương án này
              </button>
            </div>
          </div>

          <!-- Revealed Forensic Hint Panel -->
          <div v-if="hintExpanded && revealedHints.includes(activeInterrogationQuestion.questionCode)" class="ckat-hint-box">
            <strong>💡 GỢI Ý NGHIỆP VỤ TỪ TỔ PHÁP Y:</strong><br>
            {{ hintTextForQuestion(activeInterrogationQuestion) }}
          </div>
        </template>
      </div>

      <!-- Bottom Submit / Hint Dock for Questions Tab -->
      <div v-if="submitSubTab === 'questions' && activeInterrogationQuestion">
        <div class="ckat-submit-dock">
          <button
            type="button"
            class="ckat-hint-trigger"
            :class="{ revealed: revealedHints.includes(activeInterrogationQuestion.questionCode) }"
            @click="toggleHintForActiveQ(activeInterrogationQuestion)"
          >
            <div>
              <span class="ckat-hint-title">MANH MỐI</span>
              <span class="ckat-hint-cost">
                {{ revealedHints.includes(activeInterrogationQuestion.questionCode) ? 'Đã mở khóa' : '-100 điểm' }}
              </span>
            </div>
            <span style="font-size:12px;color:#d6ccc0;">{{ revealedHints.length }}/{{ visibleQuestions.length }}</span>
          </button>

          <button
            type="button"
            class="ckat-send-khoa-btn"
            :class="{
              ready: Boolean(decisionInputs[activeInterrogationQuestion.questionCode] || decisionFor(activeInterrogationQuestion.questionCode)?.selectedAnswer)
            }"
            @click="submitActiveQuestion(activeInterrogationQuestion)"
          >
            <template v-if="decisionFor(activeInterrogationQuestion.questionCode)?.consensusReached">
              ✓ ĐÃ CHỐT BÁO CÁO (CẬP NHẬT LẠI NẾU CẦN)
            </template>
            <template v-else-if="decisionFor(activeInterrogationQuestion.questionCode) && !decisionFor(activeInterrogationQuestion.questionCode).approvedPlayerKeys.includes(store.playerKey) && decisionInputs[activeInterrogationQuestion.questionCode] === decisionFor(activeInterrogationQuestion.questionCode).selectedAnswer">
              ĐỒNG Ý &amp; CHỐT ĐÁP ÁN
            </template>
            <template v-else>
              GỬI THƯỢNG ÚY KHOA
            </template>
          </button>
        </div>
        <div class="ckat-dock-footnote">
          <template v-if="store.activeRoom.currentChapterOrder < chapters.length">
            {{
              canAdvanceChapter
                ? `Chặng ${store.activeRoom.currentChapterOrder} đã hoàn tất — ${isHost ? `bấm "Mở Chặng ${store.activeRoom.currentChapterOrder + 1} →" ở thanh trên để mở hồ sơ chặng mới.` : 'chờ trưởng phòng mở chặng tiếp theo.'}`
                : `Hoàn thành thống nhất toàn bộ nhiệm vụ chặng hiện tại (${solvedQuestionsCount}/${visibleQuestions.length}) để mở khóa Chặng ${store.activeRoom.currentChapterOrder + 1}. Mở manh mối trừ 100 điểm.`
            }}
          </template>
          <template v-else>
            {{
              canAccessConfrontation
                ? 'Đã hoàn thành tất cả chặng — chuyển sang tab "⚖ Kết án & Đối chất" để chỉ mặt thủ phạm.'
                : `Cả đội cùng chọn chung một phương án (${solvedQuestionsCount}/${visibleQuestions.length}) để mở khóa Kết án & Đối chất. Mở manh mối sẽ trừ 100 điểm hồ sơ.`
            }}
          </template>
        </div>
      </div>

      <!-- TAB B: FINAL CONFRONTATION & VERDICT DOSSIER -->
      <div v-else class="ckat-interrogation-center" style="max-width:860px;">
        <div v-if="errMsg || store.error" class="ckat-alert error mb-3">{{ errMsg || store.error }}</div>

        <!-- Official Verdict Reveal once submitted -->
        <div v-if="store.activeRoom.confrontation" class="ckat-verdict-dossier">
          <div class="d-flex justify-content-between align-items-start flex-wrap gap-3 mb-3">
            <div>
              <div class="ckat-prompt-eyebrow" style="text-align:left;">HỒ SƠ KẾT ÁN CHÍNH THỨC · {{ store.activeRoom.caseDetail.summary.caseCode }}</div>
              <h2 style="margin:0;font-size:clamp(24px,3.2vw,34px);font-weight:900;text-transform:uppercase;color:#f9fafb;">
                {{ store.activeRoom.confrontation.endingTitle }}
              </h2>
            </div>
            <div class="text-end">
              <div class="ckat-verdict-stamp">{{ store.activeRoom.confrontation.outcomeTier }}</div>
              <div style="font-family:monospace;font-size:15px;font-weight:800;color:#fde68a;margin-top:8px;">
                ĐIỂM ĐỘI: {{ store.activeRoom.confrontation.teamScore }} / 100
              </div>
            </div>
          </div>

          <div
            v-if="charByCode(store.activeRoom.confrontation.accusedCharCode)"
            class="d-flex align-items-center gap-3 p-3 mb-3"
            style="background:rgba(12,10,8,0.72);border:1px solid #44352b;border-radius:4px;"
          >
            <img
              v-if="charByCode(store.activeRoom.confrontation.accusedCharCode).avatarUrl"
              :src="charByCode(store.activeRoom.confrontation.accusedCharCode).avatarUrl"
              :alt="charByCode(store.activeRoom.confrontation.accusedCharCode).name"
              style="width:68px;height:82px;object-fit:cover;border:2px solid #dc2626;"
            >
            <div>
              <div style="font-size:11px;letter-spacing:0.12em;color:#f87171;font-weight:800;">ĐỐI TƯỢNG BỊ KHỞI TỐ</div>
              <div style="font-size:18px;font-weight:800;">
                {{ charByCode(store.activeRoom.confrontation.accusedCharCode).name }}
                <code class="ms-1">{{ store.activeRoom.confrontation.accusedCharCode }}</code>
              </div>
              <div style="font-size:12px;color:#a89f94;">
                Người đại diện chốt kết án: {{ store.activeRoom.confrontation.submittedByName }}
              </div>
            </div>
          </div>

          <p style="font-size:15px;line-height:1.78;color:#efe8dc;white-space:pre-line;">
            {{ store.activeRoom.confrontation.epilogue }}
          </p>

          <div class="mt-3 pt-3 d-flex justify-content-between align-items-center flex-wrap gap-2" style="border-top:1px solid #3f3229;font-size:12px;color:#b5a99c;">
            <span>Vật chứng viện dẫn: <code>{{ store.activeRoom.confrontation.supportingEvidenceCodes }}</code></span>
            <button class="ckat-btn" @click="activeDrawer = ''">Quay lại bảng ghim →</button>
          </div>
        </div>

        <!-- Confrontation Indictment Builder Form -->
        <form v-else @submit.prevent="commitConfrontation" class="d-flex flex-column gap-4">
          <div>
            <div class="ckat-prompt-eyebrow">CHỐT HỒ SƠ KHỞI TỐ · CHỈ MỘT CƠ HỘI DUY NHẤT</div>
            <h2 class="ckat-prompt-headline" style="font-size:clamp(24px,3.6vw,38px);">CHỈ MẶT THỦ PHẠM &amp; TRÌNH BÀY BẰNG CHỨNG</h2>
          </div>

          <!-- 1. Mugshot Spotlight Selection -->
          <div>
            <div style="font-size:11px;letter-spacing:0.12em;text-transform:uppercase;color:#d6c8b8;margin-bottom:8px;font-weight:700;">
              1. CHỌN THỦ PHẠM CHÍNH BỊ BUỘC TỘI *
            </div>
            <div class="ckat-mugshot-grid">
              <div
                v-for="ch in characters"
                :key="ch.charCode"
                class="ckat-mugshot-card"
                :class="{ accused: confrontForm.accusedCharCode === ch.charCode }"
                @click="confrontForm.accusedCharCode = ch.charCode"
              >
                <div class="ckat-mugshot-photo">
                  <img v-if="ch.avatarUrl" :src="ch.avatarUrl" :alt="ch.name">
                  <span v-else>{{ charInitials(ch.name) }}</span>
                  <div v-if="confrontForm.accusedCharCode === ch.charCode" class="ckat-accused-stamp">BỊ BUỘC TỘI</div>
                </div>
                <div style="font-size:12px;font-weight:800;color:#f4efe6;">{{ ch.name }}</div>
                <div style="font-size:10px;color:#a89f94;">{{ ch.charCode }} · {{ roleLabel(ch.roleType) }}</div>
              </div>
            </div>
          </div>

          <!-- 2. Optional Accomplice quick chips -->
          <div>
            <div style="font-size:11px;letter-spacing:0.12em;text-transform:uppercase;color:#d6c8b8;margin-bottom:6px;font-weight:700;">
              2. ĐỒNG PHẠM / NGƯỜI TIẾP TAY (NẾU CÓ)
            </div>
            <div class="d-flex flex-wrap gap-2">
              <button
                v-for="ch in characters.filter(c => c.charCode !== confrontForm.accusedCharCode)"
                :key="ch.charCode"
                type="button"
                class="ckat-mission-pill"
                :class="{ active: accompliceList().includes(ch.charCode) }"
                @click="toggleAccompliceCode(ch.charCode)"
              >
                {{ ch.name }} ({{ ch.charCode }})
              </button>
            </div>
          </div>

          <!-- 3. Evidence Document Stamp Pills -->
          <div>
            <div style="font-size:11px;letter-spacing:0.12em;text-transform:uppercase;color:#d6c8b8;margin-bottom:6px;font-weight:700;">
              3. ĐÍNH KÈM VẬT CHỨNG &amp; BIÊN BẢN CHỨNG MINH * ({{ confrontForm.supportingEvidenceCodes.length }} đã chọn)
            </div>
            <div class="d-flex flex-wrap gap-2">
              <button
                v-for="d in visibleDocuments"
                :key="d.docCode"
                type="button"
                class="ckat-mission-pill"
                :class="{ active: confrontForm.supportingEvidenceCodes.includes(d.docCode) }"
                @click="toggleEvidenceCode(d.docCode)"
              >
                <span>{{ confrontForm.supportingEvidenceCodes.includes(d.docCode) ? '☑' : '☐' }} {{ d.docCode }}: {{ d.title }}</span>
              </button>
            </div>
          </div>

          <!-- 4. Situational Evidence-Driven Pressure Selection (No Free-Text Essay) -->
          <div>
            <div style="font-size:11px;letter-spacing:0.12em;text-transform:uppercase;color:#d6c8b8;margin-bottom:8px;font-weight:700;">
              4. CHỌN TÌNH HUỐNG LẬP LUẬN BUỘC NGHI PHẠM NHẬN TỘI * ({{ selectedConfrontAngles.length }} đã chọn)
            </div>
            <div class="d-flex flex-column gap-2">
              <button
                v-for="(angle, idx) in confrontationAngles"
                :key="angle.id"
                type="button"
                class="ckat-choice-card"
                :class="{ selected: selectedConfrontAngles.includes(angle.id) }"
                @click="toggleConfrontAngle(angle.id)"
              >
                <span class="ckat-choice-letter">{{ optionLetter(idx) }}</span>
                <div class="ckat-choice-body">
                  <div class="ckat-choice-title">{{ angle.title }}</div>
                  <div class="ckat-choice-desc">{{ angle.desc }}</div>
                </div>
                <span v-if="selectedConfrontAngles.includes(angle.id)" class="ckat-choice-team-pill">✓ ĐÃ CHỌN</span>
              </button>
            </div>
          </div>

          <div class="text-center">
            <button
              type="submit"
              class="ckat-send-khoa-btn ready"
              style="min-width:300px;"
              :disabled="!confrontForm.accusedCharCode || !selectedConfrontAngles.length"
            >
              ⚖ KÝ LỆNH ĐỐI CHẤT &amp; MỞ KẾT THÚC VỤ ÁN
            </button>
          </div>
        </form>
      </div>
    </div>

    <!-- MODAL: OFFICIAL DOCUMENT PAPER & HIGHLIGHTS -->
    <div v-if="activeDocObject" class="ckat-modal-backdrop" @click.self="closeDocumentModal">
      <div class="ckat-modal-card ckat-paper-modal">
        <div class="d-flex justify-content-between align-items-start mb-3 gap-2">
          <div>
            <div style="font-size:18px;font-weight:800;letter-spacing:0.06em;text-transform:uppercase;color:#f9fafb;">
              {{ activeDocObject.title }}
            </div>
            <div style="font-size:11px;letter-spacing:0.14em;color:#9ca3af;text-transform:uppercase;margin-top:2px;">
              {{ activeDocObject.docCode }} · {{ getDocTypeMeta(activeDocObject.docType).folderTitle }} · MỞ TỪ HỒ SƠ VỤ ÁN
            </div>
          </div>
          <button class="ckat-btn" @click="closeDocumentModal">✕ Đóng</button>
        </div>

        <div class="row g-3 align-items-start">
          <div class="col-12 col-lg-8">
            <div class="ckat-paper-sheet">
              <div class="ckat-paper-staple"></div>
              <template v-for="parsed in [parseOfficialDocument(activeDocObject)]" :key="activeDocObject.docCode">
                <div class="ckat-paper-masthead">
                  <div>
                    <div style="text-transform:uppercase;">{{ parsed.meta.agency }}</div>
                    <div class="ckat-paper-rule" style="text-transform:uppercase;">{{ parsed.meta.unit }}</div>
                    <div style="margin-top:4px;font-size:12px;">Số: {{ parsed.meta.docNumber }}</div>
                  </div>
                  <div>
                    <div style="font-weight:800;text-transform:uppercase;">CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</div>
                    <div class="ckat-paper-rule">Độc lập - Tự do - Hạnh phúc</div>
                    <div style="margin-top:4px;font-style:italic;font-size:12px;">{{ parsed.meta.placeDate }}</div>
                  </div>
                </div>

                <div class="ckat-paper-heading">
                  <h3>{{ parsed.meta.heading }}</h3>
                  <div class="ckat-paper-sub">{{ parsed.meta.subHeading }}</div>
                </div>

                <div v-if="activeDocObject.assetUrl" class="ckat-paper-photo-frame">
                  <img :src="activeDocObject.assetUrl" :alt="activeDocObject.title">
                  <div style="font-size:12px;color:#52525b;font-style:italic;margin-top:6px;">
                    Ảnh vật chứng / Trích xuất đính kèm hồ sơ {{ activeDocObject.docCode }}
                  </div>
                </div>

                <template v-for="(blk, bIdx) in parsed.blocks" :key="bIdx">
                  <div v-if="blk.type === 'section'" class="ckat-paper-sec">{{ blk.text }}</div>
                  <p v-else-if="blk.type === 'numbered'" class="ckat-paper-p">
                    <strong>{{ blk.lead }}</strong> {{ blk.rest }}
                  </p>
                  <p v-else-if="blk.type === 'qa'" class="ckat-qa-block">
                    <strong>{{ blk.speaker }}</strong> {{ blk.text }}
                  </p>
                  <table v-else-if="blk.type === 'table'" class="ckat-paper-table">
                    <thead>
                      <tr>
                        <th v-for="(h, hi) in blk.headers" :key="hi">{{ h }}</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr v-for="(r, ri) in blk.rows" :key="ri">
                        <td v-for="(cell, ci) in r" :key="ci">{{ cell }}</td>
                      </tr>
                    </tbody>
                  </table>
                  <p v-else class="ckat-paper-p">{{ blk.text }}</p>
                </template>

                <div class="ckat-signature-grid">
                  <div>
                    <div style="font-weight:800;text-transform:uppercase;font-size:12px;">{{ parsed.meta.signerLeftLabel }}</div>
                    <div style="font-style:italic;font-size:11px;color:#52525b;">(Ký, ghi rõ họ tên)</div>
                    <svg viewBox="0 0 140 44" style="width:120px;height:40px;margin:6px auto 2px;display:block;">
                      <path d="M14,30 Q30,10 42,26 T72,22 Q88,12 104,28 T126,24" fill="none" stroke="#1d4ed8" stroke-width="2" stroke-linecap="round" />
                    </svg>
                    <div style="font-weight:700;color:#1e3a8a;">{{ parsed.meta.signerLeftName || 'Đã ký' }}</div>
                  </div>
                  <div>
                    <div style="font-weight:800;text-transform:uppercase;font-size:12px;">{{ parsed.meta.signerRightLabel }}</div>
                    <div style="font-style:italic;font-size:11px;color:#52525b;">(Ký, ghi rõ họ tên)</div>
                    <svg viewBox="0 0 140 44" style="width:120px;height:40px;margin:6px auto 2px;display:block;">
                      <path d="M18,24 C28,8 46,34 60,18 S88,30 116,16" fill="none" stroke="#18181b" stroke-width="2" stroke-linecap="round" />
                    </svg>
                    <div style="font-weight:700;">{{ parsed.meta.signerRightName }}</div>
                  </div>

                  <!-- Red Circular Stamp Seal SVG -->
                  <svg viewBox="0 0 120 120" class="ckat-stamp-seal">
                    <circle cx="60" cy="60" r="52" fill="none" stroke="#b91c1c" stroke-width="3" />
                    <circle cx="60" cy="60" r="46" fill="none" stroke="#b91c1c" stroke-width="1" />
                    <circle cx="60" cy="60" r="30" fill="none" stroke="#b91c1c" stroke-width="1" />
                    <polygon points="60,46 63.5,56 74,56 65.5,62 68.5,72 60,66 51.5,72 54.5,62 46,56 56.5,56" fill="#b91c1c" />
                    <text x="60" y="25" text-anchor="middle" fill="#b91c1c" font-size="8" font-weight="800">CKAT DETECTIVE</text>
                    <text x="60" y="102" text-anchor="middle" fill="#b91c1c" font-size="7.5" font-weight="800">TÀI LIỆU HƯ CẤU</text>
                  </svg>
                </div>

                <div class="ckat-paper-footer">
                  <span>Số: {{ parsed.meta.docNumber }} · Tài liệu hư cấu dùng cho trò chơi</span>
                  <span>Trang 1/1</span>
                </div>
              </template>
            </div>
          </div>

          <div class="col-12 col-lg-4">
            <div class="ckat-card mb-3">
              <b class="d-block mb-2">Highlight & Ghi chú trên tài liệu này</b>
              <form @submit.prevent="submitHighlight" class="d-flex flex-column gap-2">
                <input v-model="hlForm.quoteText" class="ckat-input" required placeholder="Trích đoạn đáng chú ý *">
                <input v-model="hlForm.noteText" class="ckat-input" placeholder="Nhận xét cá nhân / cho đội">
                <select v-model="hlForm.visibility" class="ckat-select">
                  <option value="SHARED">SHARED (Cả đội thấy)</option>
                  <option value="PRIVATE">PRIVATE (Chỉ mình thấy)</option>
                </select>
                <button type="submit" class="ckat-btn ckat-btn-crimson">＋ Lưu Highlight</button>
              </form>
            </div>

            <div class="ckat-card">
              <b class="d-block mb-2">Highlights ({{ store.activeRoom.highlights.length }})</b>
              <div
                v-for="h in store.activeRoom.highlights"
                :key="h.id"
                class="p-2 mb-2"
                style="border-left:3px solid #dc2626;background:#0e1016;"
              >
                <div class="d-flex justify-content-between" style="font-size:11px;color:var(--ckat-muted);">
                  <span><code>{{ h.docCode }}</code> · {{ h.authorName }}</span>
                  <span class="ckat-badge" :class="h.ownPrivate ? 'amber' : 'crimson'">{{ h.visibility }}</span>
                </div>
                <div class="mt-1">“{{ h.quoteText }}”</div>
                <div v-if="h.noteText" style="font-size:12px;color:var(--ckat-muted);">→ {{ h.noteText }}</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- MODAL: CHARACTER DETAIL -->
    <div v-if="activeCharObject" class="ckat-modal-backdrop" @click.self="openedCharCode = null">
      <div class="ckat-modal-card" style="max-width:560px;">
        <div class="d-flex justify-content-between align-items-start mb-3">
          <div>
            <span class="ckat-badge crimson me-2">{{ activeCharObject.charCode }}</span>
            <span class="ckat-badge">{{ roleLabel(activeCharObject.roleType) }}</span>
            <h4 class="mt-2 mb-0">{{ activeCharObject.name }}</h4>
            <small style="color:var(--ckat-muted);">{{ activeCharObject.occupation || 'Hồ sơ nhân vật' }}</small>
          </div>
          <button class="ckat-btn" @click="openedCharCode = null">✕ Đóng</button>
        </div>

        <div class="ckat-card mb-2">
          <b class="d-block mb-1">Tiểu sử & Vai trò trong vụ án</b>
          <p class="m-0" style="line-height:1.6;">{{ activeCharObject.publicBio }}</p>
        </div>
        <div v-if="activeCharObject.alibiSummary" class="ckat-card">
          <b class="d-block mb-1">Tóm tắt ngoại phạm (Alibi)</b>
          <p class="m-0" style="line-height:1.6;">{{ activeCharObject.alibiSummary }}</p>
        </div>
      </div>
    </div>

    <!-- MODAL: TIMELINE & HYPOTHESES -->
    <div v-if="activeDrawer === 'boardInfo'" class="ckat-modal-backdrop" @click.self="activeDrawer = ''">
      <div class="ckat-modal-card">
        <div class="d-flex justify-content-between align-items-center mb-3">
          <h4 class="m-0">Timeline Sự Kiện & Giả Thuyết Điều Tra</h4>
          <button class="ckat-btn" @click="activeDrawer = ''">✕ Đóng</button>
        </div>
        <div class="row g-3">
          <div class="col-12 col-lg-6">
            <div class="ckat-card h-100">
              <b class="d-block mb-2">Dòng thời gian sự kiện</b>
              <div v-for="ev in store.activeRoom.caseDetail.timelineEvents" :key="ev.eventCode" class="py-2" style="border-bottom:1px solid var(--ckat-border);font-size:13px;">
                <span class="ckat-badge me-1">{{ ev.timeLabel }}</span>
                <b>{{ ev.title }}</b>
                <span v-if="ev.disputed" class="ckat-badge amber ms-1">Tranh cãi</span>
                <div style="font-size:12px;color:var(--ckat-muted);">{{ ev.description }}</div>
              </div>
            </div>
          </div>
          <div class="col-12 col-lg-6">
            <div class="ckat-card h-100">
              <b class="d-block mb-2">Các giả thuyết cạnh tranh</b>
              <div v-for="hyp in store.activeRoom.caseDetail.hypotheses" :key="hyp.hypothesisCode" class="py-2" style="border-bottom:1px solid var(--ckat-border);font-size:13px;">
                <code>{{ hyp.hypothesisCode }}</code> · <b>{{ hyp.title }}</b>
                <div style="font-size:12px;color:var(--ckat-muted);">{{ hyp.description }}</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- MODAL: TEAM NOTES & PLAYERS -->
    <div v-if="activeDrawer === 'teamNotes'" class="ckat-modal-backdrop" @click.self="activeDrawer = ''">
      <div class="ckat-modal-card" style="max-width:700px;">
        <div class="d-flex justify-content-between align-items-center mb-3">
          <h4 class="m-0">Sổ Ghi Chú Đội · Phòng {{ store.activeRoom.roomCode }}</h4>
          <button class="ckat-btn" @click="activeDrawer = ''">✕ Đóng</button>
        </div>

        <div class="mb-3 d-flex flex-wrap gap-2">
          <span v-for="p in store.activeRoom.players" :key="p.playerKey" class="ckat-badge crimson">
            {{ p.host ? '★ ' : '' }}{{ p.displayName }}
          </span>
        </div>

        <form @submit.prevent="submitNote" class="row g-2 mb-3 ckat-card">
          <div class="col-12"><input v-model="noteForm.title" class="ckat-input" required placeholder="Tiêu đề ghi chú *"></div>
          <div class="col-6"><input v-model="noteForm.linkedDocCode" class="ckat-input" placeholder="Tài liệu liên quan (vd: DOC-01)"></div>
          <div class="col-6"><input v-model="noteForm.linkedHypothesisCode" class="ckat-input" placeholder="Giả thuyết (vd: HYP-01)"></div>
          <div class="col-12"><textarea v-model="noteForm.content" rows="2" class="ckat-textarea" required placeholder="Ghi lại mâu thuẫn hoặc giả thuyết cho cả đội..."></textarea></div>
          <div class="col-12 text-end"><button type="submit" class="ckat-btn ckat-btn-crimson">＋ Đăng ghi chú</button></div>
        </form>

        <div v-for="n in store.activeRoom.teamNotes" :key="n.id" class="p-2 mb-2 ckat-card">
          <div class="d-flex justify-content-between" style="font-size:12px;">
            <b>{{ n.title }}</b>
            <span style="color:var(--ckat-muted);">{{ n.authorName }}</span>
          </div>
          <p class="m-0 mt-1" style="font-size:13px;">{{ n.content }}</p>
        </div>
      </div>
    </div>

    <!-- MODAL: SETTINGS -->
    <div v-if="activeDrawer === 'settings'" class="ckat-modal-backdrop" @click.self="activeDrawer = ''; audio.playSfx('modal_close')">
      <div class="ckat-modal-card" style="max-width:440px;">
        <div class="d-flex justify-content-between align-items-center mb-3">
          <h4 class="m-0">Tùy chọn phòng điều tra</h4>
          <button class="ckat-btn" @click="activeDrawer = ''; audio.playSfx('modal_close')">✕</button>
        </div>
        <div class="d-flex flex-column gap-2">
          <button class="ckat-btn" @click="audioSettingsOpen = true; activeDrawer = ''; audio.playSfx('modal_open')">🔊 Cài đặt âm thanh &amp; nhạc nền</button>
          <button class="ckat-btn" @click="tidyBoardLayout(); activeDrawer = ''; audio.playSfx('ui_click')">↺ Xếp gọn lại bảng ghim</button>
          <button class="ckat-btn" @click="introStep = 'duty'; activeDrawer = ''; audio.playSfx('ui_click')">👁 Xem lại màn hình Vào ca trực</button>
          <button class="ckat-btn" @click="startDutyCall(); activeDrawer = ''">📞 Nghe lại cuộc gọi báo án</button>
          <button class="ckat-btn ckat-btn-crimson" @click="activeDrawer = ''; audio.playSfx('modal_close'); store.leaveRoom()">← Rời phòng về sảnh</button>
        </div>
      </div>
    </div>

    <DetectiveAudioSettings :open="audioSettingsOpen" @close="audioSettingsOpen = false" />
  </div>
</template>
