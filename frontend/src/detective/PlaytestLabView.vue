<script setup>
import { computed, ref, watch } from 'vue'
import { useQualityStore } from './stores/useQualityStore.js'

const props = defineProps({
  selectedCase: { type: Object, default: null },
  isAdmin: { type: Boolean, default: false }
})

const quality = useQualityStore()
const busy = ref(false)
const errMsg = ref('')

const caseId = computed(() => props.selectedCase?.summary?.id || null)
const versionId = computed(() => props.selectedCase?.summary?.currentVersionId || null)

watch(caseId, id => {
  if (id) quality.fetchSimulations(id, versionId.value)
}, { immediate: true })

async function triggerSimulation() {
  if (!caseId.value) return
  busy.value = true
  errMsg.value = ''
  try {
    await quality.runSimulations(caseId.value, versionId.value)
  } catch (e) {
    errMsg.value = e.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="d-flex flex-column gap-3">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2">
      <div>
        <h4 class="m-0">Playtest Lab — Mô phỏng 5 phong cách đội chơi</h4>
        <small style="color:var(--ckat-muted);">Đánh giá khả năng suy luận, bằng chứng dễ bỏ sót, rủi ro đoán mò và độ mở của các ending.</small>
      </div>
      <button v-if="selectedCase && isAdmin" class="ckat-btn ckat-btn-crimson" :disabled="busy" @click="triggerSimulation">
        {{ busy ? '⏳ Đang mô phỏng...' : '▶ Chạy 5 Personas Simulation' }}
      </button>
    </div>

    <div v-if="errMsg" class="ckat-alert error">{{ errMsg }}</div>

    <div v-if="!selectedCase" class="ckat-empty">
      Chọn một hồ sơ trong <b>Case Library</b> để chạy mô phỏng playtest.
    </div>

    <template v-else-if="quality.simulationSummary">
      <div class="ckat-alert info">
        <b>Lưu ý:</b> {{ quality.simulationSummary.notice }}
      </div>

      <div class="row g-3">
        <div class="col-6 col-md-4">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Trạng thái mô phỏng</div>
            <div class="ckat-stat-value" style="font-size:20px;">{{ quality.simulationSummary.completedAllPersonas ? '5/5 HOÀN TẤT' : 'CHƯA ĐỦ' }}</div>
          </div>
        </div>
        <div class="col-6 col-md-4">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Tỷ lệ hoàn thành TB</div>
            <div class="ckat-stat-value">{{ Math.round(quality.simulationSummary.averageCompletionRate * 100) }}%</div>
          </div>
        </div>
        <div class="col-12 col-md-4">
          <div class="ckat-stat-card">
            <div class="ckat-stat-label">Rủi ro đoán mò cao nhất</div>
            <div class="ckat-stat-value">{{ Math.round(quality.simulationSummary.maxGuessRiskScore * 100) }}%</div>
          </div>
        </div>
      </div>

      <div class="ckat-card p-0 ckat-table-wrap">
        <table class="ckat-table">
          <thead><tr><th>Persona</th><th>Completion</th><th>Guess Risk</th><th>Ending đạt được</th><th>Bằng chứng bỏ sót</th><th>Phân tích</th></tr></thead>
          <tbody>
            <tr v-if="!quality.simulationSummary.runs?.length"><td colspan="6" class="text-center" style="color:var(--ckat-muted);">Chưa có lượt mô phỏng nào.</td></tr>
            <tr v-for="r in quality.simulationSummary.runs" :key="r.id">
              <td><b>{{ r.personaStyle }}</b></td>
              <td><span class="ckat-badge" :class="r.completionRate >= 0.7 ? 'emerald' : 'amber'">{{ Math.round(r.completionRate * 100) }}%</span></td>
              <td><span class="ckat-badge" :class="r.guessRiskScore <= 0.35 ? 'emerald' : 'crimson'">{{ Math.round(r.guessRiskScore * 100) }}%</span></td>
              <td><code>{{ r.endingReachedCode || 'NONE' }}</code></td>
              <td style="font-size:12px;">{{ r.missedEvidenceJson }}</td>
              <td style="font-size:11px;color:var(--ckat-muted);">{{ r.findingsJson }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>
