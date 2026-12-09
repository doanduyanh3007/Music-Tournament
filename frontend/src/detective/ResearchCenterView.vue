<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useAiProductionStore } from './stores/useAiProductionStore.js'

const props = defineProps({
  selectedCase: { type: Object, default: null },
  isAdmin: { type: Boolean, default: false }
})

const aiStore = useAiProductionStore()
const errMsg = ref('')
const notice = ref('')
const srcForm = ref({
  sourceTitle: '',
  sourceUrl: '',
  authorOrAgency: '',
  publishedDate: '',
  licenseNote: '',
  usedInformationSummary: ''
})

const caseId = computed(() => props.selectedCase?.summary?.id || null)
const versionId = computed(() => props.selectedCase?.summary?.currentVersionId || null)

onMounted(() => {
  aiStore.fetchResearchOverview()
})

watch(caseId, id => {
  if (id) aiStore.fetchSources(id, versionId.value)
}, { immediate: true })

async function submitSource() {
  if (!caseId.value) return
  errMsg.value = ''
  notice.value = ''
  try {
    await aiStore.addSource(caseId.value, srcForm.value, versionId.value)
    srcForm.value = {
      sourceTitle: '',
      sourceUrl: '',
      authorOrAgency: '',
      publishedDate: '',
      licenseNote: '',
      usedInformationSummary: ''
    }
    notice.value = 'Đã lưu nguồn tham khảo lịch sử công khai.'
  } catch (e) {
    errMsg.value = e.message
  }
}

async function removeSource(id) {
  errMsg.value = ''
  try {
    await aiStore.deleteSource(caseId.value, id, versionId.value)
  } catch (e) {
    errMsg.value = e.message
  }
}
</script>

<template>
  <div class="d-flex flex-column gap-3">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
      <div>
        <h4 class="m-0">Research Center — Tỷ lệ 70/30 & Nguồn Historical</h4>
        <small style="color:var(--ckat-muted);">Theo dõi tỷ lệ Original Mystery (70%) / Historical Inspiration (30%) và lưu trữ trích dẫn công khai.</small>
      </div>
      <button class="ckat-btn" @click="aiStore.fetchResearchOverview()">↻ Làm mới</button>
    </div>

    <div v-if="errMsg || aiStore.error" class="ckat-alert error">{{ errMsg || aiStore.error }}</div>
    <div v-if="notice" class="ckat-alert info">{{ notice }}</div>

    <div v-if="aiStore.researchOverview" class="ckat-card">
      <div class="row g-3 align-items-center">
        <div class="col-12 col-md-8">
          <div class="d-flex justify-content-between mb-1">
            <b>Tỷ lệ hiện tại: {{ aiStore.researchOverview.originalPercent }}% Original / {{ aiStore.researchOverview.historicalPercent }}% Historical</b>
            <span class="ckat-badge crimson">Khuyến nghị tiếp theo: {{ aiStore.researchOverview.recommendedNextType }}</span>
          </div>
          <div class="ckat-progress-track mb-2">
            <div :style="{ width: aiStore.researchOverview.originalPercent + '%', background: '#b91c1c' }"></div>
            <div :style="{ width: aiStore.researchOverview.historicalPercent + '%', background: '#d97706' }"></div>
          </div>
          <small style="color:var(--ckat-muted);">
            Tổng hồ sơ: {{ aiStore.researchOverview.totalCases }} · Tổng nguồn lịch sử đã lưu: {{ aiStore.researchOverview.totalSourcesCount }}
          </small>
        </div>
        <div class="col-12 col-md-4 text-md-end">
          <span class="ckat-badge">Mục tiêu: 70% Original / 30% Historical</span>
        </div>
      </div>
    </div>

    <div v-if="!selectedCase" class="ckat-empty">
      Chọn một hồ sơ từ <b>Case Library</b> để quản lý danh sách nguồn tham khảo công khai cho vụ án đó.
    </div>

    <template v-else>
      <form v-if="isAdmin" @submit.prevent="submitSource" class="ckat-card row g-2">
        <b class="col-12">Bổ sung nguồn tham khảo cho {{ selectedCase.summary.caseCode }}</b>
        <div class="col-12 col-md-4"><input v-model="srcForm.sourceTitle" class="ckat-input" required placeholder="Tên tài liệu / hồ sơ tòa án *"></div>
        <div class="col-12 col-md-4"><input v-model="srcForm.sourceUrl" class="ckat-input" required placeholder="URL nguồn công khai *"></div>
        <div class="col-12 col-md-4"><input v-model="srcForm.authorOrAgency" class="ckat-input" required placeholder="Tác giả / Cơ quan phát hành *"></div>
        <div class="col-6 col-md-3"><input v-model="srcForm.publishedDate" class="ckat-input" placeholder="Thời điểm xuất bản"></div>
        <div class="col-6 col-md-3"><input v-model="srcForm.licenseNote" class="ckat-input" placeholder="Giấy phép / Public Domain"></div>
        <div class="col-12 col-md-6"><input v-model="srcForm.usedInformationSummary" class="ckat-input" required placeholder="Thông tin đã sử dụng (không biến suy đoán thành sự thật lịch sử) *"></div>
        <div class="col-12 text-end"><button type="submit" class="ckat-btn ckat-btn-crimson">＋ Thêm nguồn</button></div>
      </form>

      <div class="ckat-card p-0 ckat-table-wrap">
        <table class="ckat-table">
          <thead><tr><th>Tài liệu</th><th>Tác giả / Cơ quan</th><th>Xuất bản</th><th>Thông tin sử dụng</th><th></th></tr></thead>
          <tbody>
            <tr v-if="!aiStore.sources.length"><td colspan="5" class="text-center" style="color:var(--ckat-muted);">Chưa có nguồn tham khảo cho phiên bản này.</td></tr>
            <tr v-for="s in aiStore.sources" :key="s.id">
              <td><b>{{ s.sourceTitle }}</b><div><a :href="s.sourceUrl" target="_blank" rel="noopener noreferrer" style="color:#fca5a5;font-size:12px;">{{ s.sourceUrl }}</a></div></td>
              <td>{{ s.authorOrAgency }}</td>
              <td>{{ s.publishedDate || '—' }}</td>
              <td style="font-size:12px;">{{ s.usedInformationSummary }}</td>
              <td><button v-if="isAdmin" class="ckat-btn" @click="removeSource(s.id)">Xóa</button></td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>
