<script setup>
import { computed, ref, watch } from 'vue'
import { useCaseEditorStore } from './stores/useCaseEditorStore.js'

const props = defineProps({
  selectedCase: { type: Object, default: null },
  isAdmin: { type: Boolean, default: false }
})

const editor = useCaseEditorStore()
const activeTab = ref('characters')
const feedback = ref('')
const errMsg = ref('')

const caseId = computed(() => props.selectedCase?.summary?.id || null)
const versionId = computed(() => props.selectedCase?.summary?.currentVersionId || null)
const isEditable = computed(() => {
  const s = props.selectedCase?.summary?.productionStatus
  const currentVer = props.selectedCase?.versions?.find(v => v.id === versionId.value)
  return props.isAdmin && s !== 'PUBLISHED' && !currentVer?.immutable
})

// Forms
const charForm = ref({ charCode: '', name: '', roleType: 'SUSPECT', occupation: '', publicBio: '', alibiSummary: '' })
const relForm = ref({ fromCharCode: '', toCharCode: '', relationType: 'COWORKER', publicDescription: '' })
const tlForm = ref({ eventCode: '', sequenceOrder: 1, timeLabel: '', title: '', description: '', sourceDocCode: '', involvedCharCodes: '', disputed: false })
const hypForm = ref({ hypothesisCode: '', title: '', description: '', suspectCharCode: '', competingHypothesis: true })
const docForm = ref({ docCode: '', docType: 'WITNESS_STATEMENT', title: '', contentBody: '', authorCharCode: '', publicVisible: true })
const evForm = ref({ evidenceCode: '', docCode: '', title: '', purpose: 'PROVIDE_INFO', summary: '', redHerring: false })
const chForm = ref({ chapterCode: '', chapterOrder: 1, title: '', briefing: '' })
const chDocForm = ref({ chapterCode: '', docCode: '', unlockOrder: 1 })
const qForm = ref({ chapterCode: '', questionCode: '', prompt: '', questionType: 'MULTI_CHOICE', optionsJson: '["A","B"]', maxPoints: 10 })
const chlForm = ref({ chapterCode: '', challengeCode: '', title: '', challengeType: 'CONTRADICTION_HUNT', configJson: '{}' })
const endForm = ref({ endingCode: '', title: '', endingTier: 'TRUE_SOLVE', publicSummary: '' })
const condForm = ref({ endingCode: '', conditionCode: '', conditionType: 'REQUIRED_CHALLENGE', publicRuleDescription: '', ruleExpressionJson: '{}' })

watch(caseId, async id => {
  if (id) {
    await editor.loadAllForCase(id, versionId.value)
  }
}, { immediate: true })

async function runAction(fn, successText) {
  errMsg.value = ''
  feedback.value = ''
  try {
    await fn()
    feedback.value = successText
  } catch (e) {
    errMsg.value = e.message
  }
}

function addCharacter() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/characters', 'POST', charForm.value, versionId.value)
    charForm.value = { charCode: '', name: '', roleType: 'SUSPECT', occupation: '', publicBio: '', alibiSummary: '' }
  }, 'Đã thêm nhân vật.')
}

function addRelationship() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/relationships', 'POST', relForm.value, versionId.value)
    relForm.value.publicDescription = ''
  }, 'Đã thêm quan hệ nhân vật.')
}

function addTimeline() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/timelines', 'POST', tlForm.value, versionId.value)
    tlForm.value = { eventCode: '', sequenceOrder: editor.timelines.length + 1, timeLabel: '', title: '', description: '', sourceDocCode: '', involvedCharCodes: '', disputed: false }
  }, 'Đã thêm sự kiện timeline.')
}

function addHypothesis() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/hypotheses', 'POST', hypForm.value, versionId.value)
    hypForm.value = { hypothesisCode: '', title: '', description: '', suspectCharCode: '', competingHypothesis: true }
  }, 'Đã thêm giả thuyết.')
}

function addDocument() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/documents', 'POST', docForm.value, versionId.value)
    docForm.value = { docCode: '', docType: 'WITNESS_STATEMENT', title: '', contentBody: '', authorCharCode: '', publicVisible: true }
  }, 'Đã thêm tài liệu điều tra.')
}

function addEvidence() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/evidence', 'POST', evForm.value, versionId.value)
    evForm.value = { evidenceCode: '', docCode: '', title: '', purpose: 'PROVIDE_INFO', summary: '', redHerring: false }
  }, 'Đã thêm bằng chứng.')
}

function addChapter() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/chapters', 'POST', chForm.value, versionId.value)
    chForm.value = { chapterCode: '', chapterOrder: editor.gameplay.chapters.length + 1, title: '', briefing: '' }
  }, 'Đã thêm chặng điều tra.')
}

function attachDocToChapter() {
  runAction(async () => {
    const ch = chDocForm.value.chapterCode
    await editor.mutate(caseId.value, `/chapters/${encodeURIComponent(ch)}/documents`, 'POST', {
      docCode: chDocForm.value.docCode,
      unlockOrder: chDocForm.value.unlockOrder
    }, versionId.value)
  }, 'Đã gắn tài liệu vào chặng.')
}

function addQuestion() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/questions', 'POST', qForm.value, versionId.value)
    qForm.value.prompt = ''
  }, 'Đã thêm câu hỏi chặng.')
}

function addChallenge() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/challenges', 'POST', chlForm.value, versionId.value)
    chlForm.value.title = ''
  }, 'Đã thêm thử thách.')
}

function addEnding() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/endings', 'POST', endForm.value, versionId.value)
    endForm.value = { endingCode: '', title: '', endingTier: 'TRUE_SOLVE', publicSummary: '' }
  }, 'Đã thêm Ending.')
}

function addEndingCondition() {
  runAction(async () => {
    await editor.mutate(caseId.value, '/ending-conditions', 'POST', condForm.value, versionId.value)
    condForm.value.publicRuleDescription = ''
  }, 'Đã thêm điều kiện Ending.')
}
</script>

<template>
  <div>
    <div v-if="!selectedCase" class="ckat-empty">
      Chọn một hồ sơ trong <b>Case Library</b> trước khi chỉnh sửa Story, Nhân vật, Timeline, Bằng chứng & Gameplay.
    </div>

    <template v-else>
      <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3">
        <div>
          <span class="ckat-badge crimson me-2">{{ selectedCase.summary.caseCode }}</span>
          <b style="font-size:16px;">{{ selectedCase.summary.title }}</b>
          <span class="ckat-badge ms-2">v{{ selectedCase.summary.currentVersionNumber }}</span>
        </div>
        <button class="ckat-btn" :disabled="editor.loading" @click="editor.loadAllForCase(caseId, versionId)">↻ Đồng bộ</button>
      </div>

      <div v-if="!isEditable" class="ckat-alert info">
        Phiên bản hiện tại đang ở chế độ chỉ đọc (đã khóa/phát hành hoặc tài khoản Reviewer). Để sửa, hãy tạo phiên bản mới từ Case Library.
      </div>
      <div v-if="errMsg || editor.error" class="ckat-alert error">{{ errMsg || editor.error }}</div>
      <div v-if="feedback" class="ckat-alert info">{{ feedback }}</div>

      <!-- Sub-tabs -->
      <div class="d-flex flex-wrap gap-2 mb-3">
        <button v-for="t in [
          { id: 'characters', label: `Nhân vật (${editor.characters.length})` },
          { id: 'timeline', label: `Timeline (${editor.timelines.length})` },
          { id: 'hypotheses', label: `Giả thuyết (${editor.hypotheses.length})` },
          { id: 'evidence', label: `Tài liệu & Bằng chứng (${editor.documents.length}/${editor.evidence.length})` },
          { id: 'gameplay', label: `Chặng & Thử thách (${editor.gameplay.chapters.length})` },
          { id: 'endings', label: `Endings (${editor.gameplay.endings.length})` }
        ]" :key="t.id" class="ckat-btn" :class="{ 'ckat-btn-crimson': activeTab === t.id }" @click="activeTab = t.id">
          {{ t.label }}
        </button>
      </div>

      <!-- TAB: CHARACTERS -->
      <div v-if="activeTab === 'characters'" class="d-flex flex-column gap-3">
        <form v-if="isEditable" @submit.prevent="addCharacter" class="ckat-card row g-2">
          <b class="col-12">Thêm nhân vật mới</b>
          <div class="col-6 col-md-2"><input v-model="charForm.charCode" class="ckat-input" placeholder="CHAR-01"></div>
          <div class="col-6 col-md-4"><input v-model="charForm.name" class="ckat-input" required placeholder="Họ tên nhân vật *"></div>
          <div class="col-6 col-md-3">
            <select v-model="charForm.roleType" class="ckat-select">
              <option value="SUSPECT">SUSPECT</option>
              <option value="WITNESS">WITNESS</option>
              <option value="VICTIM">VICTIM</option>
              <option value="INFORMANT">INFORMANT</option>
              <option value="OTHER">OTHER</option>
            </select>
          </div>
          <div class="col-6 col-md-3"><input v-model="charForm.occupation" class="ckat-input" placeholder="Nghề nghiệp"></div>
          <div class="col-12 col-md-6"><textarea v-model="charForm.publicBio" rows="2" class="ckat-textarea" required placeholder="Tiểu sử công khai *"></textarea></div>
          <div class="col-12 col-md-6"><textarea v-model="charForm.alibiSummary" rows="2" class="ckat-textarea" placeholder="Tóm tắt bằng chứng ngoại phạm (Alibi)"></textarea></div>
          <div class="col-12 text-end"><button class="ckat-btn ckat-btn-crimson" type="submit">＋ Lưu nhân vật</button></div>
        </form>

        <div class="ckat-card p-0 ckat-table-wrap">
          <table class="ckat-table">
            <thead><tr><th>Mã</th><th>Tên</th><th>Vai trò</th><th>Nghề nghiệp</th><th>Alibi</th><th></th></tr></thead>
            <tbody>
              <tr v-if="!editor.characters.length"><td colspan="6" class="text-center" style="color:var(--ckat-muted);">Chưa có nhân vật.</td></tr>
              <tr v-for="c in editor.characters" :key="c.id">
                <td><code>{{ c.charCode }}</code></td>
                <td><b>{{ c.name }}</b><div style="font-size:12px;color:var(--ckat-muted);">{{ c.publicBio }}</div></td>
                <td><span class="ckat-badge" :class="c.roleType === 'SUSPECT' ? 'crimson' : ''">{{ c.roleType }}</span></td>
                <td>{{ c.occupation || '—' }}</td>
                <td style="font-size:12px;">{{ c.alibiSummary || '—' }}</td>
                <td><button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/characters/${c.id}`, 'DELETE', undefined, versionId), 'Đã xóa nhân vật.')">Xóa</button></td>
              </tr>
            </tbody>
          </table>
        </div>

        <form v-if="isEditable && editor.characters.length >= 2" @submit.prevent="addRelationship" class="ckat-card row g-2">
          <b class="col-12">Thêm quan hệ giữa nhân vật</b>
          <div class="col-6 col-md-3">
            <select v-model="relForm.fromCharCode" class="ckat-select" required>
              <option value="">-- Nhân vật A --</option>
              <option v-for="c in editor.characters" :key="c.charCode" :value="c.charCode">{{ c.charCode }} - {{ c.name }}</option>
            </select>
          </div>
          <div class="col-6 col-md-3">
            <select v-model="relForm.toCharCode" class="ckat-select" required>
              <option value="">-- Nhân vật B --</option>
              <option v-for="c in editor.characters" :key="c.charCode" :value="c.charCode">{{ c.charCode }} - {{ c.name }}</option>
            </select>
          </div>
          <div class="col-12 col-md-2"><input v-model="relForm.relationType" class="ckat-input" required placeholder="COWORKER / FAMILY"></div>
          <div class="col-12 col-md-4"><input v-model="relForm.publicDescription" class="ckat-input" required placeholder="Mô tả quan hệ công khai *"></div>
          <div class="col-12 text-end"><button class="ckat-btn" type="submit">＋ Thêm quan hệ</button></div>
        </form>
        <div v-if="editor.relationships.length" class="ckat-card">
          <b class="d-block mb-2">Quan hệ nhân vật ({{ editor.relationships.length }})</b>
          <div v-for="r in editor.relationships" :key="r.id" class="d-flex justify-content-between align-items-center py-1" style="border-bottom:1px solid var(--ckat-border);">
            <span><code>{{ r.fromCharCode }}</code> → <span class="ckat-badge">{{ r.relationType }}</span> → <code>{{ r.toCharCode }}</code> · {{ r.publicDescription }}</span>
            <button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/relationships/${r.id}`, 'DELETE', undefined, versionId), 'Đã xóa quan hệ.')">✕</button>
          </div>
        </div>
      </div>

      <!-- TAB: TIMELINE -->
      <div v-else-if="activeTab === 'timeline'" class="d-flex flex-column gap-3">
        <form v-if="isEditable" @submit.prevent="addTimeline" class="ckat-card row g-2">
          <b class="col-12">Thêm mốc sự kiện Timeline</b>
          <div class="col-4 col-md-2"><input v-model="tlForm.eventCode" class="ckat-input" placeholder="EVT-01"></div>
          <div class="col-4 col-md-2"><input v-model.number="tlForm.sequenceOrder" type="number" min="1" class="ckat-input" placeholder="Thứ tự"></div>
          <div class="col-4 col-md-3"><input v-model="tlForm.timeLabel" class="ckat-input" required placeholder="21:30 - Đêm 12/10 *"></div>
          <div class="col-12 col-md-5"><input v-model="tlForm.title" class="ckat-input" required placeholder="Tên sự kiện *"></div>
          <div class="col-12 col-md-6"><input v-model="tlForm.description" class="ckat-input" required placeholder="Diễn biến sự kiện *"></div>
          <div class="col-6 col-md-3"><input v-model="tlForm.sourceDocCode" class="ckat-input" placeholder="Doc chứng minh (DOC-01)"></div>
          <div class="col-6 col-md-3 d-flex align-items-center gap-2"><input type="checkbox" v-model="tlForm.disputed"> Mốc gây tranh cãi</div>
          <div class="col-12 text-end"><button class="ckat-btn ckat-btn-crimson" type="submit">＋ Thêm sự kiện</button></div>
        </form>

        <div class="ckat-card p-0 ckat-table-wrap">
          <table class="ckat-table">
            <thead><tr><th>#</th><th>Mã</th><th>Thời điểm</th><th>Sự kiện</th><th>Nguồn</th><th>Trạng thái</th><th></th></tr></thead>
            <tbody>
              <tr v-if="!editor.timelines.length"><td colspan="7" class="text-center" style="color:var(--ckat-muted);">Chưa có sự kiện timeline.</td></tr>
              <tr v-for="e in editor.timelines" :key="e.id">
                <td>{{ e.sequenceOrder }}</td>
                <td><code>{{ e.eventCode }}</code></td>
                <td>{{ e.timeLabel }}</td>
                <td><b>{{ e.title }}</b><div style="font-size:12px;color:var(--ckat-muted);">{{ e.description }}</div></td>
                <td>{{ e.sourceDocCode || '—' }}</td>
                <td><span class="ckat-badge" :class="e.disputed ? 'amber' : 'emerald'">{{ e.disputed ? 'Disputed' : 'Consistent' }}</span></td>
                <td><button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/timelines/${e.id}`, 'DELETE', undefined, versionId), 'Đã xóa sự kiện.')">Xóa</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- TAB: HYPOTHESES -->
      <div v-else-if="activeTab === 'hypotheses'" class="d-flex flex-column gap-3">
        <form v-if="isEditable" @submit.prevent="addHypothesis" class="ckat-card row g-2">
          <b class="col-12">Thêm giả thuyết điều tra</b>
          <div class="col-4 col-md-2"><input v-model="hypForm.hypothesisCode" class="ckat-input" placeholder="HYP-01"></div>
          <div class="col-8 col-md-5"><input v-model="hypForm.title" class="ckat-input" required placeholder="Tên giả thuyết *"></div>
          <div class="col-12 col-md-3">
            <select v-model="hypForm.suspectCharCode" class="ckat-select">
              <option value="">-- Nghi phạm liên quan --</option>
              <option v-for="c in editor.characters" :key="c.charCode" :value="c.charCode">{{ c.charCode }} - {{ c.name }}</option>
            </select>
          </div>
          <div class="col-12 col-md-2 d-flex align-items-center gap-2"><input type="checkbox" v-model="hypForm.competingHypothesis"> Giả thuyết cạnh tranh</div>
          <div class="col-12"><textarea v-model="hypForm.description" rows="2" class="ckat-textarea" required placeholder="Lập luận giả thuyết *"></textarea></div>
          <div class="col-12 text-end"><button class="ckat-btn ckat-btn-crimson" type="submit">＋ Thêm giả thuyết</button></div>
        </form>

        <div class="ckat-card p-0 ckat-table-wrap">
          <table class="ckat-table">
            <thead><tr><th>Mã</th><th>Giả thuyết</th><th>Nghi phạm</th><th></th></tr></thead>
            <tbody>
              <tr v-if="!editor.hypotheses.length"><td colspan="4" class="text-center" style="color:var(--ckat-muted);">Chưa có giả thuyết.</td></tr>
              <tr v-for="h in editor.hypotheses" :key="h.id">
                <td><code>{{ h.hypothesisCode }}</code></td>
                <td><b>{{ h.title }}</b><div style="font-size:12px;color:var(--ckat-muted);">{{ h.description }}</div></td>
                <td>{{ h.suspectCharCode || '—' }}</td>
                <td><button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/hypotheses/${h.id}`, 'DELETE', undefined, versionId), 'Đã xóa giả thuyết.')">Xóa</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- TAB: DOCUMENTS & EVIDENCE -->
      <div v-else-if="activeTab === 'evidence'" class="d-flex flex-column gap-3">
        <form v-if="isEditable" @submit.prevent="addDocument" class="ckat-card row g-2">
          <b class="col-12">1. Tạo Tài liệu điều tra (Document)</b>
          <div class="col-4 col-md-2"><input v-model="docForm.docCode" class="ckat-input" placeholder="DOC-01"></div>
          <div class="col-8 col-md-3">
            <select v-model="docForm.docType" class="ckat-select">
              <option value="WITNESS_STATEMENT">Lời khai nhân chứng</option>
              <option value="SUSPECT_STATEMENT">Lời khai nghi phạm</option>
              <option value="AUTOPSY_REPORT">Báo cáo khám nghiệm</option>
              <option value="FORENSIC_REPORT">Báo cáo giám định</option>
              <option value="CAMERA_LOG">Dữ liệu camera</option>
              <option value="MESSAGE_LOG">Tin nhắn / Thư từ</option>
              <option value="FINANCIAL_RECORD">Giao dịch tài chính</option>
              <option value="SCHEDULE_LOG">Dữ liệu lịch trình</option>
              <option value="OTHER">Khác</option>
            </select>
          </div>
          <div class="col-12 col-md-4"><input v-model="docForm.title" class="ckat-input" required placeholder="Tiêu đề tài liệu *"></div>
          <div class="col-12 col-md-3">
            <select v-model="docForm.authorCharCode" class="ckat-select">
              <option value="">-- Nhân vật liên quan --</option>
              <option v-for="c in editor.characters" :key="c.charCode" :value="c.charCode">{{ c.charCode }} - {{ c.name }}</option>
            </select>
          </div>
          <div class="col-12"><textarea v-model="docForm.contentBody" rows="3" class="ckat-textarea" required placeholder="Nội dung đầy đủ tài liệu *"></textarea></div>
          <div class="col-12 text-end"><button class="ckat-btn ckat-btn-crimson" type="submit">＋ Lưu tài liệu</button></div>
        </form>

        <form v-if="isEditable && editor.documents.length" @submit.prevent="addEvidence" class="ckat-card row g-2">
          <b class="col-12">2. Trích xuất Bằng chứng (Evidence) gắn mục đích điều tra</b>
          <div class="col-4 col-md-2"><input v-model="evForm.evidenceCode" class="ckat-input" placeholder="EVD-01"></div>
          <div class="col-8 col-md-3">
            <select v-model="evForm.docCode" class="ckat-select" required>
              <option value="">-- Tài liệu nguồn * --</option>
              <option v-for="d in editor.documents" :key="d.docCode" :value="d.docCode">{{ d.docCode }} - {{ d.title }}</option>
            </select>
          </div>
          <div class="col-6 col-md-4"><input v-model="evForm.title" class="ckat-input" required placeholder="Tên bằng chứng *"></div>
          <div class="col-6 col-md-3">
            <select v-model="evForm.purpose" class="ckat-select">
              <option value="PROVIDE_INFO">Cung cấp thông tin</option>
              <option value="CONFIRM_TESTIMONY">Xác nhận lời khai</option>
              <option value="CREATE_CONTRADICTION">Tạo mâu thuẫn</option>
              <option value="ELIMINATE_SUSPECT">Loại trừ nghi phạm</option>
              <option value="SUPPORT_HYPOTHESIS">Hỗ trợ giả thuyết</option>
              <option value="REFUTE_HYPOTHESIS">Bác bỏ giả thuyết</option>
              <option value="OPEN_NEW_LEAD">Mở hướng điều tra mới</option>
            </select>
          </div>
          <div class="col-12 col-md-9"><input v-model="evForm.summary" class="ckat-input" required placeholder="Tóm tắt giá trị suy luận *"></div>
          <div class="col-12 col-md-3 d-flex align-items-center gap-2"><input type="checkbox" v-model="evForm.redHerring"> Thông tin gây nhiễu</div>
          <div class="col-12 text-end"><button class="ckat-btn" type="submit">＋ Lưu bằng chứng</button></div>
        </form>

        <div class="row g-3">
          <div class="col-12 col-lg-6">
            <div class="ckat-card p-0 ckat-table-wrap">
              <table class="ckat-table">
                <thead><tr><th>Doc</th><th>Loại</th><th>Tiêu đề</th><th></th></tr></thead>
                <tbody>
                  <tr v-if="!editor.documents.length"><td colspan="4" class="text-center" style="color:var(--ckat-muted);">Chưa có tài liệu.</td></tr>
                  <tr v-for="d in editor.documents" :key="d.id">
                    <td><code>{{ d.docCode }}</code></td>
                    <td><span class="ckat-badge">{{ d.docType }}</span></td>
                    <td><b>{{ d.title }}</b></td>
                    <td><button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/documents/${d.id}`, 'DELETE', undefined, versionId), 'Đã xóa tài liệu.')">Xóa</button></td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
          <div class="col-12 col-lg-6">
            <div class="ckat-card p-0 ckat-table-wrap">
              <table class="ckat-table">
                <thead><tr><th>Evd</th><th>Mục đích</th><th>Tên</th><th></th></tr></thead>
                <tbody>
                  <tr v-if="!editor.evidence.length"><td colspan="4" class="text-center" style="color:var(--ckat-muted);">Chưa có bằng chứng.</td></tr>
                  <tr v-for="e in editor.evidence" :key="e.id">
                    <td><code>{{ e.evidenceCode }}</code></td>
                    <td><span class="ckat-badge crimson">{{ e.purpose }}</span></td>
                    <td><b>{{ e.title }}</b> <small style="color:var(--ckat-muted);">({{ e.docCode }})</small></td>
                    <td><button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/evidence/${e.id}`, 'DELETE', undefined, versionId), 'Đã xóa bằng chứng.')">Xóa</button></td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>

      <!-- TAB: GAMEPLAY -->
      <div v-else-if="activeTab === 'gameplay'" class="d-flex flex-column gap-3">
        <form v-if="isEditable" @submit.prevent="addChapter" class="ckat-card row g-2">
          <b class="col-12">Thêm chặng điều tra (Chapter)</b>
          <div class="col-4 col-md-2"><input v-model="chForm.chapterCode" class="ckat-input" placeholder="CH-01"></div>
          <div class="col-4 col-md-2"><input v-model.number="chForm.chapterOrder" type="number" min="1" class="ckat-input"></div>
          <div class="col-4 col-md-8"><input v-model="chForm.title" class="ckat-input" required placeholder="Tên chặng *"></div>
          <div class="col-12"><textarea v-model="chForm.briefing" rows="2" class="ckat-textarea" required placeholder="Tình huống & nhiệm vụ chặng *"></textarea></div>
          <div class="col-12 text-end"><button class="ckat-btn ckat-btn-crimson" type="submit">＋ Thêm chặng</button></div>
        </form>

        <div v-if="isEditable && editor.gameplay.chapters.length" class="row g-3">
          <form v-if="editor.documents.length" @submit.prevent="attachDocToChapter" class="col-12 col-lg-6">
            <div class="ckat-card row g-2 h-100">
              <b class="col-12">Gắn tài liệu vào chặng</b>
              <div class="col-5">
                <select v-model="chDocForm.chapterCode" class="ckat-select" required>
                  <option value="">-- Chặng --</option>
                  <option v-for="ch in editor.gameplay.chapters" :key="ch.chapterCode" :value="ch.chapterCode">{{ ch.chapterCode }}</option>
                </select>
              </div>
              <div class="col-5">
                <select v-model="chDocForm.docCode" class="ckat-select" required>
                  <option value="">-- Tài liệu --</option>
                  <option v-for="d in editor.documents" :key="d.docCode" :value="d.docCode">{{ d.docCode }}</option>
                </select>
              </div>
              <div class="col-2"><button class="ckat-btn w-100" type="submit">Gắn</button></div>
            </div>
          </form>

          <form @submit.prevent="addQuestion" class="col-12 col-lg-6">
            <div class="ckat-card row g-2 h-100">
              <b class="col-12">Thêm câu hỏi suy luận</b>
              <div class="col-4">
                <select v-model="qForm.chapterCode" class="ckat-select" required>
                  <option value="">-- Chặng --</option>
                  <option v-for="ch in editor.gameplay.chapters" :key="ch.chapterCode" :value="ch.chapterCode">{{ ch.chapterCode }}</option>
                </select>
              </div>
              <div class="col-4">
                <select v-model="qForm.questionType" class="ckat-select">
                  <option value="MULTI_CHOICE">MULTI_CHOICE</option>
                  <option value="SHORT_TEXT">SHORT_TEXT</option>
                  <option value="SUSPECT_ACCUSATION">SUSPECT_ACCUSATION</option>
                  <option value="TIMELINE_ORDER">TIMELINE_ORDER</option>
                </select>
              </div>
              <div class="col-4"><input v-model.number="qForm.maxPoints" type="number" min="1" class="ckat-input" placeholder="Điểm"></div>
              <div class="col-9"><input v-model="qForm.prompt" class="ckat-input" required placeholder="Nội dung câu hỏi *"></div>
              <div class="col-3"><button class="ckat-btn w-100" type="submit">＋ Câu hỏi</button></div>
            </div>
          </form>
        </div>

        <div class="ckat-card">
          <b class="d-block mb-2">Danh sách chặng ({{ editor.gameplay.chapters.length }}) · Câu hỏi ({{ editor.gameplay.questions.length }})</b>
          <div v-if="!editor.gameplay.chapters.length" class="ckat-empty">Chưa có chặng điều tra nào.</div>
          <div v-for="ch in editor.gameplay.chapters" :key="ch.id" class="p-2 mb-2" style="border:1px solid var(--ckat-border);border-radius:6px;">
            <div class="d-flex justify-content-between">
              <div><code>{{ ch.chapterCode }}</code> · <b>Chặng {{ ch.chapterOrder }}: {{ ch.title }}</b></div>
              <button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/chapters/${ch.id}`, 'DELETE', undefined, versionId), 'Đã xóa chặng.')">Xóa</button>
            </div>
            <div style="font-size:12px;color:var(--ckat-muted);">{{ ch.briefing }}</div>
            <div class="mt-2 d-flex flex-wrap gap-1">
              <span v-for="cd in editor.gameplay.chapterDocuments.filter(x => x.chapterCode === ch.chapterCode)" :key="cd.id" class="ckat-badge">📄 {{ cd.docCode }}</span>
              <span v-for="q in editor.gameplay.questions.filter(x => x.chapterCode === ch.chapterCode)" :key="q.id" class="ckat-badge amber">❓ {{ q.questionCode }} ({{ q.maxPoints }}đ)</span>
            </div>
          </div>
        </div>
      </div>

      <!-- TAB: ENDINGS -->
      <div v-else-if="activeTab === 'endings'" class="d-flex flex-column gap-3">
        <form v-if="isEditable" @submit.prevent="addEnding" class="ckat-card row g-2">
          <b class="col-12">Thêm Ending (Public Summary — điều kiện đáp án bí mật lưu trong Sealed Vault)</b>
          <div class="col-4 col-md-2"><input v-model="endForm.endingCode" class="ckat-input" placeholder="END-01"></div>
          <div class="col-8 col-md-4"><input v-model="endForm.title" class="ckat-input" required placeholder="Tên Ending *"></div>
          <div class="col-12 col-md-3">
            <select v-model="endForm.endingTier" class="ckat-select">
              <option value="TRUE_SOLVE">TRUE_SOLVE</option>
              <option value="PARTIAL_SOLVE">PARTIAL_SOLVE</option>
              <option value="WRONG_ACCUSED">WRONG_ACCUSED</option>
              <option value="COLD_CASE">COLD_CASE</option>
            </select>
          </div>
          <div class="col-12"><textarea v-model="endForm.publicSummary" rows="2" class="ckat-textarea" required placeholder="Mô tả nhánh Ending (không lộ đáp án) *"></textarea></div>
          <div class="col-12 text-end"><button class="ckat-btn ckat-btn-crimson" type="submit">＋ Thêm Ending</button></div>
        </form>

        <form v-if="isEditable && editor.gameplay.endings.length" @submit.prevent="addEndingCondition" class="ckat-card row g-2">
          <b class="col-12">Thêm điều kiện cấu trúc cho Ending</b>
          <div class="col-4 col-md-3">
            <select v-model="condForm.endingCode" class="ckat-select" required>
              <option value="">-- Ending --</option>
              <option v-for="e in editor.gameplay.endings" :key="e.endingCode" :value="e.endingCode">{{ e.endingCode }}</option>
            </select>
          </div>
          <div class="col-4 col-md-3"><input v-model="condForm.conditionType" class="ckat-input" required placeholder="REQUIRED_CHALLENGE"></div>
          <div class="col-4 col-md-6"><input v-model="condForm.publicRuleDescription" class="ckat-input" required placeholder="Mô tả điều kiện *"></div>
          <div class="col-12 text-end"><button class="ckat-btn" type="submit">＋ Thêm điều kiện</button></div>
        </form>

        <div class="ckat-card p-0 ckat-table-wrap">
          <table class="ckat-table">
            <thead><tr><th>Mã</th><th>Tier</th><th>Ending</th><th>Điều kiện</th><th></th></tr></thead>
            <tbody>
              <tr v-if="!editor.gameplay.endings.length"><td colspan="5" class="text-center" style="color:var(--ckat-muted);">Chưa có Ending.</td></tr>
              <tr v-for="e in editor.gameplay.endings" :key="e.id">
                <td><code>{{ e.endingCode }}</code></td>
                <td><span class="ckat-badge crimson">{{ e.endingTier }}</span></td>
                <td><b>{{ e.title }}</b><div style="font-size:12px;color:var(--ckat-muted);">{{ e.publicSummary }}</div></td>
                <td>
                  <div v-for="c in editor.gameplay.endingConditions.filter(x => x.endingCode === e.endingCode)" :key="c.id" style="font-size:12px;">
                    • <code>{{ c.conditionType }}</code>: {{ c.publicRuleDescription }}
                  </div>
                </td>
                <td><button v-if="isEditable" class="ckat-btn" @click="runAction(() => editor.mutate(caseId, `/endings/${e.id}`, 'DELETE', undefined, versionId), 'Đã xóa Ending.')">Xóa</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </div>
</template>
