<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useDetectivePlayerStore } from './stores/useDetectivePlayerStore.js'
import './detective.css'

const store = useDetectivePlayerStore()
const activeTab = ref('docs')
const joinCodeInput = ref('')
const nameInput = ref(store.displayName)
const errMsg = ref('')
const notice = ref('')

// Investigation Forms
const selectedDocCode = ref('')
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

onMounted(() => {
  store.fetchPublishedCases()
  pollTimer = setInterval(() => {
    if (store.activeRoom) {
      store.refreshRoom().catch(() => {})
    }
  }, 3500)
})

onUnmounted(() => {
  if (pollTimer) clearInterval(pollTimer)
})

const unlockedChapters = computed(() => {
  const room = store.activeRoom
  if (!room) return []
  return (room.chaptersPackage?.chapters || []).filter(ch => ch.chapterOrder <= room.currentChapterOrder)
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

const activeDocument = computed(() => {
  if (!visibleDocuments.value.length) return null
  return visibleDocuments.value.find(d => d.docCode === selectedDocCode.value) || visibleDocuments.value[0]
})

const visibleQuestions = computed(() => {
  const chCodes = new Set(unlockedChapters.value.map(c => c.chapterCode))
  return (store.activeRoom?.chaptersPackage?.questions || []).filter(q => chCodes.has(q.chapterCode))
})

const isHost = computed(() => store.activeRoom?.hostPlayerKey === store.playerKey)

async function openRoomForCase(caseId) {
  errMsg.value = ''
  store.setDisplayName(nameInput.value)
  try {
    await store.createRoom(caseId)
    activeTab.value = 'docs'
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
    activeTab.value = 'docs'
  } catch (e) {
    errMsg.value = e.message
  }
}

async function submitHighlight() {
  if (!activeDocument.value) return
  errMsg.value = ''
  try {
    await store.addHighlight({
      docCode: activeDocument.value.docCode,
      quoteText: hlForm.value.quoteText,
      noteText: hlForm.value.noteText,
      visibility: hlForm.value.visibility,
      color: hlForm.value.color
    })
    hlForm.value.quoteText = ''
    hlForm.value.noteText = ''
  } catch (e) {
    errMsg.value = e.message
  }
}

async function submitNote() {
  errMsg.value = ''
  try {
    await store.addTeamNote(noteForm.value)
    noteForm.value = { title: '', content: '', linkedDocCode: '', linkedHypothesisCode: '' }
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
  } catch (e) {
    errMsg.value = e.message
  }
}

async function commitConfrontation() {
  errMsg.value = ''
  notice.value = ''
  try {
    const res = await store.submitConfrontation(confrontForm.value)
    notice.value = `Kết thúc điều tra: ${res.endingTitle} (Team Score: ${res.teamScore}/100).`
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
  <div class="ckat-studio" style="min-height: 620px;">
    <header class="ckat-header">
      <div class="ckat-brand">
        <div class="ckat-crest">🕵</div>
        <div>
          <h3>CkaT Detective — Cooperative Investigation Portal</h3>
          <small>Điều tra đồng đội · Ghi chú & Highlight riêng/chia sẻ · Thống nhất kết luận nhóm</small>
        </div>
      </div>

      <div class="d-flex align-items-center gap-2 flex-wrap">
        <input v-model="nameInput" class="ckat-input" style="width:160px;" placeholder="Tên thám tử" @change="store.setDisplayName(nameInput)">
        <button v-if="store.activeRoom" class="ckat-btn" @click="store.leaveRoom()">← Rời phòng</button>
        <button v-else class="ckat-btn" :disabled="store.loading" @click="store.fetchPublishedCases()">↻ Làm mới</button>
      </div>
    </header>

    <main class="ckat-main">
      <div v-if="errMsg || store.error" class="ckat-alert error">{{ errMsg || store.error }}</div>
      <div v-if="notice" class="ckat-alert info">{{ notice }}</div>

      <!-- LOBBY: PUBLISHED CASES & JOIN BY CODE -->
      <template v-if="!store.activeRoom">
        <div class="ckat-card mb-3">
          <div class="row g-2 align-items-center">
            <div class="col-12 col-md-5">
              <b>Tham gia phòng điều tra bằng mã phòng</b>
              <div style="font-size:12px;color:var(--ckat-muted);">Nhập mã 6 ký tự từ bạn bè để cùng xem tài liệu và thảo luận qua Discord.</div>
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
                <button class="ckat-btn ckat-btn-crimson w-100" @click="openRoomForCase(c.id)">＋ Tạo phòng Co-op</button>
              </div>
            </div>
          </div>
        </div>
      </template>

      <!-- ACTIVE CO-OP ROOM -->
      <template v-else>
        <div class="ckat-card mb-3 d-flex justify-content-between align-items-center flex-wrap gap-2">
          <div>
            <span class="ckat-badge crimson me-2">ROOM: {{ store.activeRoom.roomCode }}</span>
            <b>{{ store.activeRoom.caseDetail.summary.title }}</b>
            <span class="ckat-badge ms-2">Chặng {{ store.activeRoom.currentChapterOrder }} / {{ store.activeRoom.chaptersPackage.chapters.length }}</span>
            <span class="ckat-badge ms-1">Locked Ver #{{ store.activeRoom.lockedVersionId }}</span>
          </div>
          <div class="d-flex align-items-center gap-2 flex-wrap">
            <span v-for="p in store.activeRoom.players" :key="p.playerKey" class="ckat-badge">
              {{ p.host ? '★ ' : '' }}{{ p.displayName }}
            </span>
            <button
              v-if="isHost && store.activeRoom.currentChapterOrder < store.activeRoom.chaptersPackage.chapters.length"
              class="ckat-btn ckat-btn-crimson"
              @click="store.advanceChapter()"
            >
              Mở chặng tiếp theo →
            </button>
          </div>
        </div>

        <!-- Tabs -->
        <div class="d-flex flex-wrap gap-2 mb-3">
          <button class="ckat-btn" :class="{ 'ckat-btn-crimson': activeTab === 'docs' }" @click="activeTab = 'docs'">
            📄 Tài liệu & Highlight ({{ visibleDocuments.length }})
          </button>
          <button class="ckat-btn" :class="{ 'ckat-btn-crimson': activeTab === 'board' }" @click="activeTab = 'board'">
            🕵 Nghi phạm, Timeline & Giả thuyết
          </button>
          <button class="ckat-btn" :class="{ 'ckat-btn-crimson': activeTab === 'team' }" @click="activeTab = 'team'">
            💬 Ghi chú & Thống nhất đội ({{ store.activeRoom.teamNotes.length }})
          </button>
          <button class="ckat-btn" :class="{ 'ckat-btn-crimson': activeTab === 'confront' }" @click="activeTab = 'confront'">
            ⚖ Đối chất & Kết cục
          </button>
        </div>

        <!-- TAB 1: DOCUMENTS & HIGHLIGHTS -->
        <div v-if="activeTab === 'docs'" class="row g-3">
          <div class="col-12 col-md-4">
            <div class="ckat-card d-flex flex-column gap-2">
              <b>Hồ sơ mở khóa</b>
              <button
                v-for="d in visibleDocuments"
                :key="d.docCode"
                class="ckat-nav-btn"
                :class="{ active: activeDocument?.docCode === d.docCode }"
                @click="selectedDocCode = d.docCode"
              >
                <span><code>{{ d.docCode }}</code> · {{ d.title }}</span>
              </button>
            </div>
          </div>

          <div class="col-12 col-md-8">
            <div v-if="activeDocument" class="ckat-card mb-3">
              <div class="d-flex justify-content-between mb-2">
                <b>{{ activeDocument.title }}</b>
                <span class="ckat-badge">{{ activeDocument.docType }}</span>
              </div>
              <p style="white-space:pre-wrap;line-height:1.65;">{{ activeDocument.contentBody }}</p>

              <form @submit.prevent="submitHighlight" class="mt-3 pt-3 row g-2" style="border-top:1px solid var(--ckat-border);">
                <b class="col-12" style="font-size:12px;">Tạo Highlight & Ghi chú trên tài liệu này</b>
                <div class="col-12 col-md-6"><input v-model="hlForm.quoteText" class="ckat-input" required placeholder="Trích đoạn đáng chú ý *"></div>
                <div class="col-12 col-md-6"><input v-model="hlForm.noteText" class="ckat-input" placeholder="Nhận xét cá nhân / cho đội"></div>
                <div class="col-6 col-md-4">
                  <select v-model="hlForm.visibility" class="ckat-select">
                    <option value="SHARED">SHARED (Cả đội thấy)</option>
                    <option value="PRIVATE">PRIVATE (Chỉ mình thấy)</option>
                  </select>
                </div>
                <div class="col-6 col-md-8 text-end">
                  <button type="submit" class="ckat-btn ckat-btn-crimson">＋ Lưu Highlight</button>
                </div>
              </form>
            </div>

            <div class="ckat-card">
              <b class="d-block mb-2">Highlights trên phòng ({{ store.activeRoom.highlights.length }})</b>
              <div v-for="h in store.activeRoom.highlights" :key="h.id" class="p-2 mb-2" style="border-left:3px solid #dc2626;background:#0e1016;">
                <div class="d-flex justify-content-between" style="font-size:11px;color:var(--ckat-muted);">
                  <span><code>{{ h.docCode }}</code> · bởi {{ h.authorName }}</span>
                  <span class="ckat-badge" :class="h.ownPrivate ? 'amber' : 'crimson'">{{ h.visibility }}</span>
                </div>
                <div class="mt-1">“{{ h.quoteText }}”</div>
                <div v-if="h.noteText" style="font-size:12px;color:var(--ckat-muted);">→ {{ h.noteText }}</div>
              </div>
            </div>
          </div>
        </div>

        <!-- TAB 2: SUSPECTS, TIMELINE, HYPOTHESES -->
        <div v-else-if="activeTab === 'board'" class="row g-3">
          <div class="col-12 col-lg-6">
            <div class="ckat-card h-100">
              <b class="d-block mb-2">Nhân vật & Lời khai ngoại phạm</b>
              <div v-for="ch in store.activeRoom.caseDetail.characters" :key="ch.charCode" class="p-2 mb-2" style="border:1px solid var(--ckat-border);border-radius:6px;">
                <div class="d-flex justify-content-between">
                  <b>{{ ch.name }} (<code>{{ ch.charCode }}</code>)</b>
                  <span class="ckat-badge crimson">{{ ch.roleType }}</span>
                </div>
                <div style="font-size:12px;color:var(--ckat-muted);">{{ ch.occupation }} · {{ ch.publicBio }}</div>
                <div v-if="ch.alibiSummary" style="font-size:12px;margin-top:4px;"><b>Alibi:</b> {{ ch.alibiSummary }}</div>
              </div>
            </div>
          </div>

          <div class="col-12 col-lg-6">
            <div class="ckat-card mb-3">
              <b class="d-block mb-2">Dòng thời gian sự kiện</b>
              <div v-for="ev in store.activeRoom.caseDetail.timelineEvents" :key="ev.eventCode" class="py-1" style="border-bottom:1px solid var(--ckat-border);font-size:13px;">
                <span class="ckat-badge me-1">{{ ev.timeLabel }}</span>
                <b>{{ ev.title }}</b>
                <span v-if="ev.disputed" class="ckat-badge amber ms-1">Tranh cãi</span>
                <div style="font-size:12px;color:var(--ckat-muted);">{{ ev.description }}</div>
              </div>
            </div>

            <div class="ckat-card">
              <b class="d-block mb-2">Các giả thuyết điều tra</b>
              <div v-for="hyp in store.activeRoom.caseDetail.hypotheses" :key="hyp.hypothesisCode" class="py-1" style="border-bottom:1px solid var(--ckat-border);font-size:13px;">
                <code>{{ hyp.hypothesisCode }}</code> · <b>{{ hyp.title }}</b>
                <div style="font-size:12px;color:var(--ckat-muted);">{{ hyp.description }}</div>
              </div>
            </div>
          </div>
        </div>

        <!-- TAB 3: TEAM NOTES & CONSENSUS DECISIONS -->
        <div v-else-if="activeTab === 'team'" class="row g-3">
          <div class="col-12 col-lg-6">
            <div class="ckat-card mb-3">
              <b class="d-block mb-2">Ghi chú suy luận chung của đội</b>
              <form @submit.prevent="submitNote" class="row g-2 mb-3">
                <div class="col-12"><input v-model="noteForm.title" class="ckat-input" required placeholder="Tiêu đề ghi chú *"></div>
                <div class="col-6"><input v-model="noteForm.linkedDocCode" class="ckat-input" placeholder="Doc liên quan (DOC-01)"></div>
                <div class="col-6"><input v-model="noteForm.linkedHypothesisCode" class="ckat-input" placeholder="Giả thuyết (HYP-01)"></div>
                <div class="col-12"><textarea v-model="noteForm.content" rows="2" class="ckat-textarea" required placeholder="Phân tích cho cả đội..."></textarea></div>
                <div class="col-12 text-end"><button type="submit" class="ckat-btn ckat-btn-crimson">＋ Đăng ghi chú</button></div>
              </form>

              <div v-for="n in store.activeRoom.teamNotes" :key="n.id" class="p-2 mb-2" style="border:1px solid var(--ckat-border);border-radius:6px;">
                <div class="d-flex justify-content-between" style="font-size:12px;">
                  <b>{{ n.title }}</b>
                  <span style="color:var(--ckat-muted);">{{ n.authorName }}</span>
                </div>
                <p class="m-0 mt-1" style="font-size:13px;">{{ n.content }}</p>
              </div>
            </div>
          </div>

          <div class="col-12 col-lg-6">
            <div class="ckat-card">
              <b class="d-block mb-2">Thống nhất câu hỏi theo đội (Consensus)</b>
              <div v-for="q in visibleQuestions" :key="q.questionCode" class="p-2 mb-2" style="border:1px solid var(--ckat-border);border-radius:6px;">
                <div class="d-flex justify-content-between">
                  <code>{{ q.questionCode }}</code>
                  <span class="ckat-badge">{{ q.maxPoints }} điểm đội</span>
                </div>
                <p class="my-1"><b>{{ q.prompt }}</b></p>

                <div class="d-flex gap-2 flex-wrap mb-2">
                  <select v-if="parseOptions(q.optionsJson).length" v-model="decisionInputs[q.questionCode]" class="ckat-select" style="max-width:240px;">
                    <option value="">-- Chọn phương án --</option>
                    <option v-for="opt in parseOptions(q.optionsJson)" :key="opt" :value="opt">{{ opt }}</option>
                  </select>
                  <input v-else v-model="decisionInputs[q.questionCode]" class="ckat-input" style="max-width:240px;" placeholder="Nhập phương án...">
                  <button class="ckat-btn" @click="proposeOrAgree(q)">Đề xuất</button>
                </div>

                <div v-if="decisionFor(q.questionCode)" class="d-flex justify-content-between align-items-center" style="font-size:12px;background:#0e1016;padding:6px 10px;border-radius:6px;">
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
          </div>
        </div>

        <!-- TAB 4: CONFRONTATION & ENDING -->
        <div v-else-if="activeTab === 'confront'">
          <div v-if="store.activeRoom.confrontation" class="ckat-card">
            <div class="d-flex justify-content-between align-items-center mb-2">
              <h4 class="m-0">Kết quả đối chất của đội: {{ store.activeRoom.confrontation.endingTitle }}</h4>
              <span class="ckat-badge crimson" style="font-size:14px;">
                {{ store.activeRoom.confrontation.outcomeTier }} · Team Score: {{ store.activeRoom.confrontation.teamScore }}/100
              </span>
            </div>
            <p style="line-height:1.65;">{{ store.activeRoom.confrontation.epilogue }}</p>
            <div style="font-size:12px;color:var(--ckat-muted);">
              Đội đã buộc tội: <code>{{ store.activeRoom.confrontation.accusedCharCode }}</code> ·
              Bằng chứng trình bày: <code>{{ store.activeRoom.confrontation.supportingEvidenceCodes }}</code> ·
              Đại diện nộp: {{ store.activeRoom.confrontation.submittedByName }}
            </div>
          </div>

          <form v-else @submit.prevent="commitConfrontation" class="ckat-card row g-3">
            <b class="col-12">Nộp kết luận đối chất cuối cùng của cả đội (Chấm điểm cấp độ đội nhóm)</b>
            <div class="col-12 col-md-6">
              <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Nghi phạm bị buộc tội *</label>
              <select v-model="confrontForm.accusedCharCode" class="ckat-select" required>
                <option value="">-- Chọn thủ phạm / chủ mưu --</option>
                <option v-for="ch in store.activeRoom.caseDetail.characters" :key="ch.charCode" :value="ch.charCode">
                  {{ ch.charCode }} — {{ ch.name }} ({{ ch.roleType }})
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
      </template>
    </main>
  </div>
</template>
