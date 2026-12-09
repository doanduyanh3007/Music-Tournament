<script setup>
import { onMounted, ref } from 'vue'
import { detectiveRequest } from './detectiveApi.js'
import { useCaseStudioStore } from './stores/useCaseStudioStore.js'

const props = defineProps({
  isAdmin: { type: Boolean, default: false }
})

const studio = useCaseStudioStore()
const releases = ref([])
const loading = ref(false)
const errMsg = ref('')
const notice = ref('')

const rollbackCaseId = ref(null)
const rollbackVersions = ref([])
const rollbackTargetVerId = ref('')
const rollbackReason = ref('')

async function loadReleases() {
  loading.value = true
  errMsg.value = ''
  try {
    releases.value = await detectiveRequest('/admin/releases')
  } catch (e) {
    errMsg.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(loadReleases)

async function publish(caseId) {
  errMsg.value = ''
  notice.value = ''
  try {
    const res = await detectiveRequest(`/admin/cases/${caseId}/publish`, { method: 'POST' })
    notice.value = `Đã phát hành ${res.caseCode} (v${res.currentVersionNumber}).`
    await Promise.all([loadReleases(), studio.fetchCases(), studio.fetchDashboard()])
  } catch (e) {
    errMsg.value = e.message
  }
}

async function openRollback(caseId) {
  rollbackCaseId.value = caseId
  rollbackTargetVerId.value = ''
  rollbackReason.value = ''
  rollbackVersions.value = await detectiveRequest(`/admin/cases/${caseId}/versions`)
}

async function submitRollback() {
  errMsg.value = ''
  notice.value = ''
  try {
    const res = await detectiveRequest(`/admin/cases/${rollbackCaseId.value}/rollback`, {
      method: 'POST',
      body: JSON.stringify({
        targetVersionId: Number(rollbackTargetVerId.value),
        reason: rollbackReason.value
      })
    })
    notice.value = `Đã rollback ${res.caseCode} về version ID #${res.publishedVersionId}.`
    rollbackCaseId.value = null
    await Promise.all([loadReleases(), studio.fetchCases(), studio.fetchDashboard()])
  } catch (e) {
    errMsg.value = e.message
  }
}

async function archive(caseId) {
  errMsg.value = ''
  notice.value = ''
  try {
    const res = await detectiveRequest(`/admin/cases/${caseId}/archive`, {
      method: 'POST',
      body: JSON.stringify({ reason: 'Lưu trữ từ Release Manager' })
    })
    notice.value = `Đã lưu trữ ${res.caseCode}.`
    await Promise.all([loadReleases(), studio.fetchCases(), studio.fetchDashboard()])
  } catch (e) {
    errMsg.value = e.message
  }
}
</script>

<template>
  <div class="d-flex flex-column gap-3">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
      <div>
        <h4 class="m-0">Release Manager — Phát hành & Version Rollback</h4>
        <small style="color:var(--ckat-muted);">Chỉ phát hành hồ sơ đã APPROVED. Phòng chơi đang hoạt động tiếp tục chạy phiên bản đã khóa khi bắt đầu.</small>
      </div>
      <button class="ckat-btn" @click="loadReleases">↻ Làm mới</button>
    </div>

    <div v-if="errMsg" class="ckat-alert error">{{ errMsg }}</div>
    <div v-if="notice" class="ckat-alert info">{{ notice }}</div>

    <div v-if="loading && !releases.length" class="ckat-empty">Đang tải danh sách phát hành...</div>
    <div v-else-if="!releases.length" class="ckat-empty">
      Chưa có hồ sơ nào được duyệt (APPROVED) hoặc phát hành (PUBLISHED).
    </div>
    <div v-else class="ckat-card p-0 ckat-table-wrap">
      <table class="ckat-table">
        <thead><tr><th>Code</th><th>Vụ án</th><th>Độ khó</th><th>Version hiện tại</th><th>Production</th><th>Publication</th><th>Thao tác</th></tr></thead>
        <tbody>
          <tr v-for="c in releases" :key="c.id">
            <td><code>{{ c.caseCode }}</code></td>
            <td><b>{{ c.title }}</b></td>
            <td>{{ c.difficulty }}</td>
            <td>v{{ c.currentVersionNumber }} <small style="color:var(--ckat-muted);">(PubVer #{{ c.publishedVersionId || '—' }})</small></td>
            <td><span class="ckat-badge">{{ c.productionStatus }}</span></td>
            <td><span class="ckat-badge" :class="c.publicationStatus === 'PUBLISHED' ? 'emerald' : ''">{{ c.publicationStatus }}</span></td>
            <td>
              <div v-if="isAdmin" class="d-flex gap-1 flex-wrap">
                <button v-if="c.productionStatus === 'APPROVED'" class="ckat-btn ckat-btn-crimson" @click="publish(c.id)">🚀 Publish</button>
                <button v-if="c.publishedVersionId" class="ckat-btn" @click="openRollback(c.id)">↺ Rollback</button>
                <button v-if="c.publicationStatus === 'PUBLISHED'" class="ckat-btn" @click="archive(c.id)">Archive</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <form v-if="rollbackCaseId && isAdmin" @submit.prevent="submitRollback" class="ckat-card row g-2">
      <b class="col-12">Rollback phiên bản phát hành</b>
      <div class="col-12 col-md-4">
        <select v-model="rollbackTargetVerId" class="ckat-select" required>
          <option value="">-- Chọn phiên bản đã duyệt/phát hành --</option>
          <option v-for="v in rollbackVersions.filter(x => x.status === 'PUBLISHED' || x.status === 'APPROVED')" :key="v.id" :value="v.id">
            v{{ v.versionNumber }} ({{ v.versionTag }}) — #{{ v.id }}
          </option>
        </select>
      </div>
      <div class="col-12 col-md-6">
        <input v-model="rollbackReason" class="ckat-input" required placeholder="Lý do rollback *">
      </div>
      <div class="col-12 col-md-2 d-flex gap-1">
        <button type="submit" class="ckat-btn ckat-btn-crimson flex-grow-1">Xác nhận</button>
        <button type="button" class="ckat-btn" @click="rollbackCaseId = null">Hủy</button>
      </div>
    </form>
  </div>
</template>
