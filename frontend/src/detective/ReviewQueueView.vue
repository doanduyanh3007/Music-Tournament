<script setup>
import { onMounted, ref } from 'vue'
import { useQualityStore } from './stores/useQualityStore.js'
import { useCaseStudioStore } from './stores/useCaseStudioStore.js'

const quality = useQualityStore()
const studio = useCaseStudioStore()
const selectedItem = ref(null)
const commentText = ref('')
const errMsg = ref('')
const notice = ref('')

onMounted(() => {
  quality.fetchReviewQueue()
})

async function handleDecision(type) {
  if (!selectedItem.value) return
  errMsg.value = ''
  notice.value = ''
  const id = selectedItem.value.caseId
  try {
    if (type === 'APPROVE') {
      await quality.approveCase(id, commentText.value)
      notice.value = `Đã duyệt hồ sơ ${selectedItem.value.caseCode} (APPROVED).`
    } else if (type === 'REVISION') {
      await quality.requestRevision(id, commentText.value)
      notice.value = `Đã trả lại chỉnh sửa ${selectedItem.value.caseCode} (REVISING).`
    } else {
      await quality.rejectCase(id, commentText.value)
      notice.value = `Đã từ chối hồ sơ ${selectedItem.value.caseCode} (REJECTED).`
    }
    commentText.value = ''
    selectedItem.value = quality.reviewQueue.find(i => i.caseId === id) || null
    await Promise.all([studio.fetchCases(), studio.fetchDashboard()])
  } catch (e) {
    errMsg.value = e.message
  }
}
</script>

<template>
  <div class="d-flex flex-column gap-3">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
      <div>
        <h4 class="m-0">Human Review Queue (Blind-Safe)</h4>
        <small style="color:var(--ckat-muted);">Chỉ hiển thị thông tin công khai, báo cáo kiểm định và tài liệu public — tuyệt đối không lộ thủ phạm hay đáp án.</small>
      </div>
      <button class="ckat-btn" @click="quality.fetchReviewQueue()">↻ Làm mới</button>
    </div>

    <div v-if="errMsg || quality.error" class="ckat-alert error">{{ errMsg || quality.error }}</div>
    <div v-if="notice" class="ckat-alert info">{{ notice }}</div>

    <div v-if="quality.loading && !quality.reviewQueue.length" class="ckat-empty">Đang tải Review Queue...</div>
    <div v-else-if="!quality.reviewQueue.length" class="ckat-empty">
      Chưa có hồ sơ nào trong hàng đợi duyệt (`READY_FOR_REVIEW` / `REVISING` / `APPROVED`).
    </div>

    <div v-else class="ckat-card p-0 ckat-table-wrap">
      <table class="ckat-table">
        <thead><tr><th>Code</th><th>Tên vụ án</th><th>Độ khó</th><th>Cấu trúc</th><th>Trạng thái</th><th>Validation</th><th></th></tr></thead>
        <tbody>
          <tr v-for="item in quality.reviewQueue" :key="item.caseId">
            <td><code>{{ item.caseCode }}</code></td>
            <td><b>{{ item.title }}</b><div style="font-size:12px;color:var(--ckat-muted);">{{ item.nonSpoilerDescription }}</div></td>
            <td>{{ item.difficulty }}</td>
            <td>{{ item.chapterCount }} chặng · {{ item.suspectCount }} NP · v{{ item.versionNumber }}</td>
            <td><span class="ckat-badge crimson">{{ item.productionStatus }}</span></td>
            <td><span class="ckat-badge" :class="item.validationStatus === 'PASSED' ? 'emerald' : 'amber'">{{ item.validationStatus }}</span></td>
            <td><button class="ckat-btn" @click="selectedItem = item">Xem & Duyệt</button></td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- Review Inspection Drawer -->
    <div v-if="selectedItem" class="ckat-card">
      <div class="d-flex justify-content-between align-items-start mb-3">
        <div>
          <span class="ckat-badge crimson me-2">{{ selectedItem.caseCode }}</span>
          <b style="font-size:16px;">{{ selectedItem.title }}</b>
          <p class="mt-1 mb-0" style="color:var(--ckat-muted);">{{ selectedItem.nonSpoilerDescription }}</p>
        </div>
        <span class="ckat-badge">{{ selectedItem.productionStatus }}</span>
      </div>

      <div class="row g-3 mb-3">
        <div class="col-12 col-md-6">
          <div class="ckat-card" style="background:#0e1016;">
            <b class="d-block mb-2">Tài liệu Public ({{ selectedItem.publicDocuments.length }})</b>
            <div v-for="d in selectedItem.publicDocuments" :key="d.docCode" class="mb-2 pb-2" style="border-bottom:1px solid var(--ckat-border);font-size:12px;">
              <div><code>{{ d.docCode }}</code> · <span class="ckat-badge">{{ d.docType }}</span> · <b>{{ d.title }}</b></div>
              <div style="color:var(--ckat-muted);margin-top:4px;">{{ d.contentBody }}</div>
            </div>
          </div>
        </div>

        <div class="col-12 col-md-6">
          <div class="ckat-card" style="background:#0e1016;">
            <b class="d-block mb-2">Báo cáo kiểm định & Vấn đề còn tồn tại</b>
            <div style="font-size:12px;color:var(--ckat-muted);" class="mb-2">
              Critical: {{ selectedItem.validationReport?.criticalCount || 0 }} ·
              High: {{ selectedItem.validationReport?.highCount || 0 }} ·
              Medium: {{ selectedItem.validationReport?.mediumCount || 0 }} ·
              Low: {{ selectedItem.validationReport?.lowCount || 0 }}
            </div>
            <div v-if="selectedItem.reviewHistory.length">
              <b style="font-size:12px;">Lịch sử duyệt:</b>
              <div v-for="rh in selectedItem.reviewHistory" :key="rh.id" style="font-size:12px;color:var(--ckat-muted);">
                • <b>{{ rh.decision }}</b> bởi {{ rh.reviewerUsername }}: {{ rh.comment }}
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="d-flex flex-column gap-2">
        <textarea v-model="commentText" rows="2" class="ckat-textarea" placeholder="Nhận xét / Lý do (bắt buộc nếu Request Revision hoặc Reject)"></textarea>
        <div class="d-flex justify-content-end gap-2 flex-wrap">
          <button class="ckat-btn" @click="handleDecision('REJECT')">✕ Reject</button>
          <button class="ckat-btn" style="border-color:#d97706;color:#fcd34d;" @click="handleDecision('REVISION')">↺ Request Revision</button>
          <button
            class="ckat-btn ckat-btn-crimson"
            :disabled="selectedItem.productionStatus !== 'READY_FOR_REVIEW'"
            @click="handleDecision('APPROVE')"
          >
            ✓ Approve Case
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
