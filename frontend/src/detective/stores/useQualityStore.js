import { defineStore } from 'pinia'
import { ref } from 'vue'
import { detectiveRequest } from '../detectiveApi.js'

export const useQualityStore = defineStore('caseQuality', () => {
  const validationReport = ref(null)
  const simulationSummary = ref(null)
  const reviewQueue = ref([])
  const loading = ref(false)
  const error = ref('')

  async function fetchValidation(caseId, versionId = null) {
    if (!caseId) return
    loading.value = true
    error.value = ''
    try {
      const q = versionId ? `?versionId=${versionId}` : ''
      validationReport.value = await detectiveRequest(`/admin/cases/${caseId}/validation${q}`)
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }

  async function runValidation(caseId, versionId = null) {
    const q = versionId ? `?versionId=${versionId}` : ''
    validationReport.value = await detectiveRequest(`/admin/cases/${caseId}/validate${q}`, { method: 'POST' })
    return validationReport.value
  }

  async function resolveIssue(caseId, issueId, resolutionNote, versionId = null) {
    await detectiveRequest(`/admin/cases/${caseId}/validation/issues/${issueId}/resolve`, {
      method: 'POST',
      body: JSON.stringify({ resolutionNote })
    })
    await fetchValidation(caseId, versionId)
  }

  async function fetchSimulations(caseId, versionId = null) {
    if (!caseId) return
    const q = versionId ? `?versionId=${versionId}` : ''
    simulationSummary.value = await detectiveRequest(`/admin/cases/${caseId}/simulations${q}`)
  }

  async function runSimulations(caseId, versionId = null) {
    const q = versionId ? `?versionId=${versionId}` : ''
    simulationSummary.value = await detectiveRequest(`/admin/cases/${caseId}/simulate${q}`, { method: 'POST' })
    return simulationSummary.value
  }

  async function submitForReview(caseId, versionId = null) {
    const q = versionId ? `?versionId=${versionId}` : ''
    return await detectiveRequest(`/admin/cases/${caseId}/submit-review${q}`, { method: 'POST' })
  }

  async function fetchReviewQueue() {
    loading.value = true
    error.value = ''
    try {
      reviewQueue.value = await detectiveRequest('/admin/review-queue')
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }

  async function approveCase(caseId, comment = '') {
    await detectiveRequest(`/admin/cases/${caseId}/approve`, {
      method: 'POST',
      body: JSON.stringify({ comment })
    })
    await fetchReviewQueue()
  }

  async function requestRevision(caseId, comment) {
    await detectiveRequest(`/admin/cases/${caseId}/revision`, {
      method: 'POST',
      body: JSON.stringify({ comment })
    })
    await fetchReviewQueue()
  }

  async function rejectCase(caseId, comment) {
    await detectiveRequest(`/admin/cases/${caseId}/reject`, {
      method: 'POST',
      body: JSON.stringify({ comment })
    })
    await fetchReviewQueue()
  }

  return {
    validationReport,
    simulationSummary,
    reviewQueue,
    loading,
    error,
    fetchValidation,
    runValidation,
    resolveIssue,
    fetchSimulations,
    runSimulations,
    submitForReview,
    fetchReviewQueue,
    approveCase,
    requestRevision,
    rejectCase
  }
})
