<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useDetectivePlayerStore } from './stores/useDetectivePlayerStore.js'
import './detective.css'

const store = useDetectivePlayerStore()

// Lobby & error/notice states
const joinCodeInput = ref('')
const nameInput = ref(store.displayName)
const errMsg = ref('')
const boardToast = ref('')
let toastTimer = null

// Screen flow: 'intro' (Vào ca trực) -> 'board' (Bảng ghim điều tra)
const showDutyIntro = ref(true)
const soundEnabled = ref(false)
const currentClock = ref('')
const selectedChapterOrder = ref(1)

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
    const skippedIntro = localStorage.getItem(storageKey('intro_done')) === '1'
    showDutyIntro.value = !skippedIntro
  } catch {
    cardPositions.value = {}
    redStrings.value = []
    unsealedFolders.value = []
    viewedDocs.value = []
    showDutyIntro.value = true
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
  } catch {}
}

function enterDutyShift() {
  showDutyIntro.value = false
  try {
    localStorage.setItem(storageKey('intro_done'), '1')
  } catch {}
  resetBoardView()
}

onMounted(() => {
  updateClockString()
  clockTimer = setInterval(updateClockString, 15000)
  store.fetchPublishedCases()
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
})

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
  return 1000 + agreed * 50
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
    showToast(`Đã bóc ${group.title}: ${group.docs.length} tài liệu.`)
  }
}

function openDocumentModal(doc) {
  openedDocCode.value = doc.docCode
  if (!viewedDocs.value.includes(doc.docCode)) {
    viewedDocs.value = [...viewedDocs.value, doc.docCode]
    saveRoomUiState()
  }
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
    } else {
      if (dc.cardId.startsWith('DOC:')) {
        const doc = visibleDocuments.value.find(d => `DOC:${d.docCode}` === dc.cardId)
        if (doc) openDocumentModal(doc)
      } else if (dc.cardId.startsWith('CHAR:')) {
        openedCharCode.value = dc.cardId.slice(5)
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
    showToast('Đã nối dây chỉ đỏ giữa 2 manh mối.')
  }
  connectingFrom.value = null
}

function removeRedString(id) {
  redStrings.value = redStrings.value.filter(s => s.id !== id)
  saveRoomUiState()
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
    showToast('Đã đăng ghi chú cho cả đội.')
  } catch (e) {
    errMsg.value = e.message
  }
}

async function proposeOrAgree(q, customAnswer = null) {
  errMsg.value = ''
  const answer = customAnswer !== null ? customAnswer : (decisionInputs.value[q.questionCode] || '')
  if (!answer.trim()) {
    errMsg.value = 'Hãy nhập hoặc chọn đáp án trước khi thống nhất.'
    return
  }
  try {
    await store.submitTeamDecision({
      chapterCode: q.chapterCode,
      questionCode: q.questionCode,
      selectedAnswer: answer
    })
    showToast('Đã ghi nhận lựa chọn đồng thuận của đội.')
  } catch (e) {
    errMsg.value = e.message
  }
}

async function commitConfrontation() {
  errMsg.value = ''
  try {
    const res = await store.submitConfrontation(confrontForm.value)
    showToast(`Kết thúc điều tra: ${res.endingTitle} (Điểm đội: ${res.teamScore}/100)`)
  } catch (e) {
    errMsg.value = e.message
  }
}

async function handleAdvanceChapter() {
  errMsg.value = ''
  try {
    await store.advanceChapter()
    selectedChapterOrder.value = store.activeRoom.currentChapterOrder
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
          <input v-model="nameInput" class="ckat-input" style="width:160px;" placeholder="Tên điều tra viên" @change="store.setDisplayName(nameInput)">
          <button class="ckat-btn" :disabled="store.loading" @click="store.fetchPublishedCases()">↻ Làm mới</button>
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
      v-else-if="showDutyIntro"
      class="ckat-intro-screen"
      style="background-image: url('/detective-duty-desk.jpg');"
    >
      <div class="ckat-intro-scrim"></div>

      <div class="ckat-intro-topbar">
        <button class="ckat-btn" @click="store.leaveRoom()">← Rời phòng</button>
        <div class="d-flex align-items-center gap-2">
          <button class="ckat-btn" @click="soundEnabled = !soundEnabled">
            {{ soundEnabled ? 'ÂM THANH: BẬT' : 'ÂM THANH: TẮT' }}
          </button>
          <button class="ckat-btn" @click="enterDutyShift">BỎ QUA →</button>
        </div>
      </div>

      <div class="ckat-intro-content">
        <div class="ckat-intro-clock">{{ currentClock }}</div>
        <div class="ckat-intro-sub">
          HỒ SƠ {{ store.activeRoom.caseDetail.summary.caseCode }} · PHÒNG CO-OP {{ store.activeRoom.roomCode }}<br>
          TỔ ĐIỀU TRA HÌNH SỰ · CKAT DETECTIVE
        </div>
        <div class="ckat-intro-copy">
          Bạn là điều tra viên trực ban.<br>
          <strong>{{ store.activeRoom.caseDetail.summary.title }}</strong><br>
          {{ store.activeRoom.caseDetail.summary.publicDescription }}
        </div>
        <button class="ckat-duty-btn" @click="enterDutyShift">VÀO CA TRỰC</button>
      </div>

      <div class="ckat-intro-footer d-flex justify-content-between flex-wrap gap-2">
        <span>🎧 NÊN ĐEO TAI NGHE · THẢO LUẬN CÙNG ĐỘI QUA DISCORD</span>
        <span>ĐỒNG ĐỘI TRONG PHÒNG ({{ store.activeRoom.players.length }}): {{ store.activeRoom.players.map(p => p.displayName).join(', ') }}</span>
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
          <button class="ckat-btn" @click="activeDrawer = activeDrawer === 'boardInfo' ? '' : 'boardInfo'">
            🕸 Nghi phạm & Giả thuyết
          </button>
          <button class="ckat-btn" @click="activeDrawer = activeDrawer === 'teamNotes' ? '' : 'teamNotes'">
            💬 Ghi chú đội ({{ store.activeRoom.teamNotes.length }})
          </button>
          <button class="ckat-btn" title="Cài đặt phòng" @click="activeDrawer = activeDrawer === 'settings' ? '' : 'settings'">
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
        <button class="ckat-submit-cta" @click="activeDrawer = 'submit'">
          {{ store.activeRoom.confrontation ? 'XEM KẾT QUẢ ĐIỀU TRA' : 'GỬI KẾT QUẢ' }}
        </button>
      </div>
    </section>

    <!-- MODAL: OFFICIAL DOCUMENT PAPER & HIGHLIGHTS -->
    <div v-if="activeDocObject" class="ckat-modal-backdrop" @click.self="openedDocCode = null">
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
          <button class="ckat-btn" @click="openedDocCode = null">✕ Đóng</button>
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

    <!-- MODAL: SUBMIT RESULTS (TEAM QUESTIONS + CONFRONTATION) -->
    <div v-if="activeDrawer === 'submit'" class="ckat-modal-backdrop" @click.self="activeDrawer = ''">
      <div class="ckat-modal-card">
        <div class="d-flex justify-content-between align-items-center mb-3 flex-wrap gap-2">
          <div class="d-flex gap-2">
            <button class="ckat-btn" :class="{ 'ckat-btn-crimson': submitSubTab === 'questions' }" @click="submitSubTab = 'questions'">
              📋 Nhiệm vụ chặng ({{ visibleQuestions.length }})
            </button>
            <button class="ckat-btn" :class="{ 'ckat-btn-crimson': submitSubTab === 'confront' }" @click="submitSubTab = 'confront'">
              ⚖ Kết án & Đối chất cuối cùng
            </button>
          </div>
          <button class="ckat-btn" @click="activeDrawer = ''">✕ Đóng</button>
        </div>

        <div v-if="submitSubTab === 'questions'" class="d-flex flex-column gap-3">
          <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
            <small style="color:var(--ckat-muted);">Cả đội cùng đề xuất và bấm Đồng ý để chốt đáp án từng nhiệm vụ.</small>
            <button
              v-if="isHost && store.activeRoom.currentChapterOrder < chapters.length"
              class="ckat-btn ckat-btn-crimson"
              @click="handleAdvanceChapter"
            >
              Mở Chặng {{ store.activeRoom.currentChapterOrder + 1 }} →
            </button>
          </div>

          <div v-for="q in visibleQuestions" :key="q.questionCode" class="ckat-card">
            <div class="d-flex justify-content-between mb-1">
              <code>{{ q.questionCode }} ({{ q.chapterCode }})</code>
              <span class="ckat-badge">{{ q.maxPoints }} điểm đội</span>
            </div>
            <p class="mb-2"><b>{{ q.prompt }}</b></p>

            <div class="d-flex gap-2 flex-wrap mb-2">
              <select v-if="parseOptions(q.optionsJson).length" v-model="decisionInputs[q.questionCode]" class="ckat-select" style="max-width:280px;">
                <option value="">-- Chọn phương án --</option>
                <option v-for="opt in parseOptions(q.optionsJson)" :key="opt" :value="opt">{{ opt }}</option>
              </select>
              <input v-else v-model="decisionInputs[q.questionCode]" class="ckat-input" style="max-width:280px;" placeholder="Nhập phương án...">
              <button class="ckat-btn" @click="proposeOrAgree(q)">Đề xuất</button>
            </div>

            <div v-if="decisionFor(q.questionCode)" class="d-flex justify-content-between align-items-center flex-wrap gap-2 p-2" style="font-size:12px;background:#0e1016;border-radius:6px;">
              <span>
                Đề xuất: <b>{{ decisionFor(q.questionCode).selectedAnswer }}</b>
                ({{ decisionFor(q.questionCode).approvedPlayerKeys.length }} đồng ý)
              </span>
              <div class="d-flex align-items-center gap-2">
                <span class="ckat-badge" :class="decisionFor(q.questionCode).consensusReached ? 'emerald' : 'amber'">
                  {{ decisionFor(q.questionCode).consensusReached ? 'ĐÃ THỐNG NHẤT' : 'CHỜ ĐỒNG Ý' }}
                </span>
                <button
                  v-if="!decisionFor(q.questionCode).approvedPlayerKeys.includes(store.playerKey)"
                  class="ckat-btn ckat-btn-crimson"
                  @click="proposeOrAgree(q, decisionFor(q.questionCode).selectedAnswer)"
                >
                  Đồng ý
                </button>
              </div>
            </div>
          </div>
        </div>

        <div v-else>
          <div v-if="store.activeRoom.confrontation" class="ckat-card">
            <div class="d-flex justify-content-between align-items-center mb-2 flex-wrap gap-2">
              <h4 class="m-0">{{ store.activeRoom.confrontation.endingTitle }}</h4>
              <span class="ckat-badge crimson" style="font-size:14px;">
                {{ store.activeRoom.confrontation.outcomeTier }} · Điểm đội: {{ store.activeRoom.confrontation.teamScore }}/100
              </span>
            </div>
            <p style="line-height:1.7;">{{ store.activeRoom.confrontation.epilogue }}</p>
            <div style="font-size:12px;color:var(--ckat-muted);">
              Buộc tội: <code>{{ store.activeRoom.confrontation.accusedCharCode }}</code> ·
              Chứng cứ trình bày: <code>{{ store.activeRoom.confrontation.supportingEvidenceCodes }}</code> ·
              Người nộp thay đội: {{ store.activeRoom.confrontation.submittedByName }}
            </div>
          </div>

          <form v-else @submit.prevent="commitConfrontation" class="row g-3">
            <div class="col-12 col-md-6">
              <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Nghi phạm bị buộc tội *</label>
              <select v-model="confrontForm.accusedCharCode" class="ckat-select" required>
                <option value="">-- Chọn thủ phạm / chủ mưu --</option>
                <option v-for="ch in characters" :key="ch.charCode" :value="ch.charCode">
                  {{ ch.charCode }} — {{ ch.name }} ({{ roleLabel(ch.roleType) }})
                </option>
              </select>
            </div>
            <div class="col-12 col-md-6">
              <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Đồng phạm (nếu có, mã nhân vật)</label>
              <input v-model="confrontForm.accompliceCharCodes" class="ckat-input" placeholder="CHAR-03">
            </div>
            <div class="col-12">
              <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Chọn tài liệu chứng minh hỗ trợ buộc tội *</label>
              <div class="d-flex flex-wrap gap-2">
                <label v-for="d in store.activeRoom.documents" :key="d.docCode" class="ckat-badge" style="cursor:pointer;">
                  <input type="checkbox" :value="d.docCode" v-model="confrontForm.supportingEvidenceCodes" class="me-1">
                  {{ d.docCode }}: {{ d.title }}
                </label>
              </div>
            </div>
            <div class="col-12">
              <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Lập luận tổng hợp của đội *</label>
              <textarea v-model="confrontForm.reasoningSummary" rows="3" class="ckat-textarea" required placeholder="Trình bày chuỗi suy luận, mâu thuẫn đã phát hiện và động cơ..."></textarea>
            </div>
            <div class="col-12 text-end">
              <button type="submit" class="ckat-btn ckat-btn-crimson">⚖ Chốt đối chất & Xem Ending</button>
            </div>
          </form>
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
    <div v-if="activeDrawer === 'settings'" class="ckat-modal-backdrop" @click.self="activeDrawer = ''">
      <div class="ckat-modal-card" style="max-width:440px;">
        <div class="d-flex justify-content-between align-items-center mb-3">
          <h4 class="m-0">Tùy chọn phòng điều tra</h4>
          <button class="ckat-btn" @click="activeDrawer = ''">✕</button>
        </div>
        <div class="d-flex flex-column gap-2">
          <button class="ckat-btn" @click="tidyBoardLayout(); activeDrawer = ''">↺ Xếp gọn lại bảng ghim</button>
          <button class="ckat-btn" @click="showDutyIntro = true; activeDrawer = ''">👁 Xem lại màn hình Vào ca trực</button>
          <button class="ckat-btn ckat-btn-crimson" @click="activeDrawer = ''; store.leaveRoom()">← Rời phòng về sảnh</button>
        </div>
      </div>
    </div>
  </div>
</template>
