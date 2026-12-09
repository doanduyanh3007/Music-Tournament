<script setup>
import { computed, ref, watch } from 'vue'
import { useQualityStore } from './stores/useQualityStore.js'
import { useCaseStudioStore } from './stores/useCaseStudioStore.js'

const props = defineProps({
  selectedCase: { type: Object, default: null },
  isAdmin: { type: Boolean, default: false }
})

const quality = useQualityStore()
const studio = useCaseStudioStore()
const busy = ref(false)
const errMsg = ref('')
const notice = ref('')
const resolveDrafts = ref({})

const caseId = computed(() => props.selectedCase?.summary?.id || null)
const versionId = computed(() => props.selectedCase?.summary?.currentVersionId || null)

watch(caseId, id => {
  if (id) quality.fetchValidation(id, versionId.value)
}, { immediate: true })

async function runFullValidation() {
  if (!caseId.value) return
  busy.value = true
  errMsg.value = ''
  notice.value = ''
  try {
    const res = await quality.runValidation(caseId.value, versionId.value)
    await Promise.all([studio.selectCase(caseId.value), studio.fetchCases(), studio.fetchDashboard()])
    notice.value = `Validation Run #${res.runId}: ${res.status} (ReadyForReview=${res.readyForReview}).`
  } catch (e) {
    errMsg.value = e.message
  } finally {
    busy.value = false
  }
}

async function submitResolve(issueId) {
  const note = (resolveDrafts.value[issueId] || '').trim()
  if (!note) {
    errMsg.value = 'Vui lòng nhập giải trình trước khi đánh dấu đã xử lý.'
    return
  }
  errMsg.value = ''
  try {
    await quality.resolveIssue(caseId.value, issueId, note, versionId.value)
    await Promise.all([studio.selectCase(caseId.value), studio.fetchCases()])
    notice.value = `Đã xử lý issue #${issueId}.`
  } catch (e) {
    errMsg.value = e.message
  }
}

async function sendToReviewQueue() {
  errMsg.value = ''
  notice.value = ''
  try {
    await quality.submitForReview(caseId.value, versionId.value)
    await Promise.all([studio.selectCase(caseId.value), studio.fetchCases(), studio.fetchDashboard()])
    notice.value = 'Đã đưa hồ sơ sang Human Review Queue (READY_FOR_REVIEW).'
  } catch (e) {
    errMsg.value = e.message
  }
}
</script>

<template>
  <div class="d-flex flex-column gap-3">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
      <div>
        <h4 class="m-0">Validation Lab — Structural, Security & 5 AI Auditors</h4>
        <small style="color:var(--ckat-muted);">Độc lập hoàn toàn với Story Engine. Chặn phát hành nếu còn lỗi CRITICAL hoặc HIGH chưa xử lý.</small>
      </div>
      <div v-if="selectedCase && isAdmin" class="d-flex gap-2">
        <button class="ckat-btn ckat-btn-crimson" :disabled="busy" @click="runFullValidation">
          {{ busy ? '⏳ Đang kiểm định...' : '🔍 Chạy Full Validation' }}
        </button>
        <button
          v-if="quality.validationReport?.readyForReview"
          class="ckat-btn"
          style="border-color:#10b981;color:#6ee7b7;"
          @click="sendToReviewQueue"
        >
          ✓ Đưa vào Review Queue
        </button>
      </div>
    </div>

    <div v-if="errMsg || quality.error" class="ckat-alert error">{{ errMsg || quality.error }}</div>
    <div v-if="notice" class="ckat-alert info">{{ notice }}</div>

    <div v-if="!selectedCase" class="ckat-empty">
      Chọn một hồ sơ trong <b>Case Library</b> để kiểm định chất lượng và logic.
    </div>

    <template v-else-if="quality.validationReport">
      <div class="row g-3">
        <div class="col-6 col-md-3">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Trạng thái</div>
            <div class="ckat-stat-value" style="font-size:20px;">{{ quality.validationReport.status || 'NOT_RUN' }}</div>
          </div>
        </div>
        <div class="col-6 col-md-3">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Structural / Security</div>
            <div class="ckat-stat-value" style="font-size:18px;">
              {{ quality.validationReport.structuralPassed ? 'PASS' : 'FAIL' }} / {{ quality.validationReport.securityPassed ? 'PASS' : 'FAIL' }}
            </div>
          </div>
        </div>
        <div class="col-6 col-md-3">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Chưa xử lý (C / H / M / L)</div>
            <div class="ckat-stat-value" style="font-size:18px;">
              {{ quality.validationReport.criticalCount }} / {{ quality.validationReport.highCount }} / {{ quality.validationReport.mediumCount }} / {{ quality.validationReport.lowCount }}
            </div>
          </div>
        </div>
        <div class="col-6 col-md-3">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Cổng Review Queue</div>
            <div class="ckat-stat-value" style="font-size:18px;">
              {{ quality.validationReport.readyForReview ? 'READY' : 'BLOCKED' }}
            </div>
          </div>
        </div>
      </div>

      <!-- 5 AI Auditors -->
      <div v-if="quality.validationReport.agents?.length" class="ckat-card">
        <b class="d-block mb-2">5 Vai trò Kiểm định Logic Độc lập</b>
        <div class="row g-2">
          <div v-for="ag in quality.validationReport.agents" :key="ag.id" class="col-12 col-md-4">
            <div class="p-2" style="border:1px solid var(--ckat-border);border-radius:6px;background:#0e1016;">
              <div class="d-flex justify-content-between align-items-center mb-1">
                <b>{{ ag.agentName }}</b>
                <span class="ckat-badge" :class="ag.verdict === 'PASS' ? 'emerald' : ag.verdict === 'WARN' ? 'amber' : 'crimson'">{{ ag.verdict }}</span>
              </div>
              <small style="color:var(--ckat-muted);font-size:11px;">{{ ag.reportJson }}</small>
            </div>
          </div>
        </div>
      </div>

      <!-- Validation Issues -->
      <div class="ckat-card p-0 ckat-table-wrap">
        <table class="ckat-table">
          <thead><tr><th>Severity</th><th>Agent</th><th>Vấn đề & Gợi ý</th><th>Trạng thái</th><th>Xử lý</th></tr></thead>
          <tbody>
            <tr v-if="!quality.validationReport.issues?.length"><td colspan="5" class="text-center" style="color:var(--ckat-muted);">Không có lỗi kiểm định nào.</td></tr>
            <tr v-for="iss in quality.validationReport.issues" :key="iss.id">
              <td><span class="ckat-badge" :class="iss.severity === 'CRITICAL' || iss.severity === 'HIGH' ? 'crimson' : iss.severity === 'MEDIUM' ? 'amber' : ''">{{ iss.severity }}</span></td>
              <td><code>{{ iss.agentRole }}</code><div style="font-size:11px;color:var(--ckat-muted);">{{ iss.targetRef }}</div></td>
              <td><b>{{ iss.message }}</b><div style="font-size:12px;color:var(--ckat-muted);">{{ iss.suggestion }}</div></td>
              <td><span class="ckat-badge" :class="iss.resolved ? 'emerald' : ''">{{ iss.resolved ? 'Resolved' : 'Open' }}</span></td>
              <td>
                <div v-if="!iss.resolved && isAdmin && iss.severity !== 'CRITICAL'" class="d-flex gap-1">
                  <input v-model="resolveDrafts[iss.id]" class="ckat-input" placeholder="Giải trình..." style="min-width:140px;">
                  <button class="ckat-btn" @click="submitResolve(iss.id)">Xác nhận</button>
                </div>
                <small v-else-if="iss.resolved" style="color:var(--ckat-muted);">{{ iss.resolutionNote }}</small>
                <small v-else-if="iss.severity === 'CRITICAL'" style="color:#fca5a5;">Phải sửa gốc & chạy lại</small>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>
