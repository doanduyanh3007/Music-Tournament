<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useAiProductionStore } from './stores/useAiProductionStore.js'
import { useCaseStudioStore } from './stores/useCaseStudioStore.js'

const props = defineProps({
  selectedCase: { type: Object, default: null },
  isAdmin: { type: Boolean, default: false }
})

const aiStore = useAiProductionStore()
const studio = useCaseStudioStore()
const running = ref(false)
const errMsg = ref('')
const notice = ref('')

const caseId = computed(() => props.selectedCase?.summary?.id || null)
const versionId = computed(() => props.selectedCase?.summary?.currentVersionId || null)

onMounted(() => {
  aiStore.fetchDifficultyConfigs()
})

watch(caseId, id => {
  if (id) aiStore.fetchCaseJobs(id)
}, { immediate: true })

async function startGeneration() {
  if (!caseId.value) return
  errMsg.value = ''
  notice.value = ''
  running.value = true
  try {
    const res = await aiStore.runGeneratePipeline(caseId.value, false, versionId.value)
    await Promise.all([studio.selectCase(caseId.value), studio.fetchCases(), studio.fetchDashboard()])
    notice.value = `Đã hoàn thành AI Production Pipeline (${res.providerMode} · ${res.modelName}).`
  } catch (e) {
    errMsg.value = e.message
    await aiStore.fetchCaseJobs(caseId.value)
  } finally {
    running.value = false
  }
}

async function runDifficultyEval() {
  if (!caseId.value) return
  errMsg.value = ''
  notice.value = ''
  try {
    const res = await aiStore.evaluateDifficulty(caseId.value, true, versionId.value)
    await Promise.all([studio.selectCase(caseId.value), studio.fetchCases(), studio.fetchDashboard()])
    notice.value = `Difficulty Engine gán độ khó: ${res.assignedDifficulty} (Score=${res.complexityScore}).`
  } catch (e) {
    errMsg.value = e.message
  }
}
</script>

<template>
  <div class="d-flex flex-column gap-3">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
      <div>
        <h4 class="m-0">AI Production Engine & Difficulty Engine</h4>
        <small style="color:var(--ckat-muted);">Pipeline nhiều chặng có JSON Schema validation, retry policy và niêm phong tự động vào Sealed Vault.</small>
      </div>
      <div v-if="aiStore.pipelineStatus" class="d-flex gap-2">
        <span class="ckat-badge" :class="aiStore.pipelineStatus.externalConfigured ? 'emerald' : 'amber'">
          Mode: {{ aiStore.pipelineStatus.providerMode }} ({{ aiStore.pipelineStatus.modelName }})
        </span>
      </div>
    </div>

    <div v-if="errMsg" class="ckat-alert error">{{ errMsg }}</div>
    <div v-if="notice" class="ckat-alert info">{{ notice }}</div>

    <!-- Difficulty Config Overview -->
    <div v-if="aiStore.difficultyConfigs.length" class="ckat-card">
      <b class="d-block mb-2">Cấu hình Difficulty Engine (4 cấp độ & phân phối mục tiêu)</b>
      <div class="row g-2">
        <div v-for="cfg in aiStore.difficultyConfigs" :key="cfg.difficulty" class="col-6 col-md-3">
          <div class="p-2" style="border:1px solid var(--ckat-border);border-radius:6px;background:#0e1016;">
            <div class="d-flex justify-content-between">
              <b>{{ cfg.difficulty }}</b>
              <span class="ckat-badge crimson">{{ cfg.targetDistributionPercent }}%</span>
            </div>
            <small style="color:var(--ckat-muted);">
              NP: {{ cfg.minSuspects }}–{{ cfg.maxSuspects }} · Chặng ≥{{ cfg.minChapters }} · Doc ≥{{ cfg.minDocuments }}
            </small>
          </div>
        </div>
      </div>
    </div>

    <div v-if="!selectedCase" class="ckat-empty">
      Chọn một hồ sơ nháp trống trong <b>Case Library</b> để chạy AI Production Pipeline hoặc đánh giá độ khó.
    </div>

    <template v-else>
      <div class="ckat-card d-flex justify-content-between align-items-center flex-wrap gap-2">
        <div>
          <span class="ckat-badge crimson me-2">{{ selectedCase.summary.caseCode }}</span>
          <b>{{ selectedCase.summary.title }}</b>
          <span class="ckat-badge ms-2">v{{ selectedCase.summary.currentVersionNumber }} · {{ selectedCase.summary.productionStatus }}</span>
        </div>
        <div class="d-flex gap-2 flex-wrap">
          <button v-if="isAdmin" class="ckat-btn" @click="runDifficultyEval">⚖ Đánh giá độ khó</button>
          <button v-if="isAdmin" class="ckat-btn ckat-btn-crimson" :disabled="running" @click="startGeneration">
            {{ running ? '⏳ Đang sản xuất 8 stages...' : '⚡ Chạy AI Production Pipeline' }}
          </button>
        </div>
      </div>

      <div v-if="aiStore.difficultyAssessment" class="ckat-card">
        <b class="d-block mb-1">Kết quả Difficulty Assessment: {{ aiStore.difficultyAssessment.assignedDifficulty }}</b>
        <small style="color:var(--ckat-muted);">{{ aiStore.difficultyAssessment.rationale }}</small>
      </div>

      <div class="ckat-card p-0 ckat-table-wrap">
        <table class="ckat-table">
          <thead><tr><th>ID</th><th>Pipeline Stage</th><th>Status</th><th>Retries</th><th>Output Summary (Sealed Redacted)</th><th>Lỗi</th></tr></thead>
          <tbody>
            <tr v-if="!aiStore.pipelineStatus?.jobs?.length"><td colspan="6" class="text-center" style="color:var(--ckat-muted);">Chưa có AI Job nào cho hồ sơ này.</td></tr>
            <tr v-for="j in aiStore.pipelineStatus?.jobs || []" :key="j.id">
              <td>#{{ j.id }}</td>
              <td><code>{{ j.pipelineStage }}</code></td>
              <td><span class="ckat-badge" :class="j.status === 'COMPLETED' ? 'emerald' : j.status === 'FAILED' ? 'crimson' : 'amber'">{{ j.status }}</span></td>
              <td>{{ j.retryCount }}/{{ j.maxRetries }}</td>
              <td style="max-width:340px;font-size:11px;color:var(--ckat-muted);overflow:hidden;text-overflow:ellipsis;white-space:nowrap;" :title="j.outputSummaryJson">
                {{ j.outputSummaryJson || '—' }}
              </td>
              <td style="color:#fca5a5;font-size:12px;">{{ j.errorMessage || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>
