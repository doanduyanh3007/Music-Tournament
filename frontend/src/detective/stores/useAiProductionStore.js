import { defineStore } from 'pinia'
import { ref } from 'vue'
import { detectiveRequest } from '../detectiveApi.js'

export const useAiProductionStore = defineStore('aiProduction', () => {
  const researchOverview = ref(null)
  const sources = ref([])
  const difficultyConfigs = ref([])
  const difficultyAssessment = ref(null)
  const pipelineStatus = ref(null)
  const loading = ref(false)
  const error = ref('')

  async function fetchResearchOverview() {
    loading.value = true
    error.value = ''
    try {
      researchOverview.value = await detectiveRequest('/admin/research/overview')
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }

  async function fetchSources(caseId, versionId = null) {
    if (!caseId) {
      sources.value = []
      return
    }
    const q = versionId ? `?versionId=${versionId}` : ''
    sources.value = await detectiveRequest(`/admin/cases/${caseId}/sources${q}`)
  }

  async function addSource(caseId, payload, versionId = null) {
    const q = versionId ? `?versionId=${versionId}` : ''
    await detectiveRequest(`/admin/cases/${caseId}/sources${q}`, {
      method: 'POST',
      body: JSON.stringify(payload)
    })
    await Promise.all([fetchSources(caseId, versionId), fetchResearchOverview()])
  }

  async function deleteSource(caseId, sourceId, versionId = null) {
    await detectiveRequest(`/admin/cases/${caseId}/sources/${sourceId}`, { method: 'DELETE' })
    await Promise.all([fetchSources(caseId, versionId), fetchResearchOverview()])
  }

  async function fetchDifficultyConfigs() {
    difficultyConfigs.value = await detectiveRequest('/admin/difficulty/config')
  }

  async function evaluateDifficulty(caseId, apply = true, versionId = null) {
    const params = new URLSearchParams()
    params.set('apply', String(apply))
    if (versionId) params.set('versionId', String(versionId))
    difficultyAssessment.value = await detectiveRequest(`/admin/cases/${caseId}/difficulty/evaluate?${params}`, {
      method: 'POST'
    })
    return difficultyAssessment.value
  }

  async function fetchCaseJobs(caseId) {
    if (!caseId) {
      pipelineStatus.value = null
      return
    }
    pipelineStatus.value = await detectiveRequest(`/admin/cases/${caseId}/jobs`)
  }

  async function runGeneratePipeline(caseId, asyncMode = false, versionId = null) {
    const params = new URLSearchParams()
    params.set('async', String(asyncMode))
    if (versionId) params.set('versionId', String(versionId))
    pipelineStatus.value = await detectiveRequest(`/admin/cases/${caseId}/generate?${params}`, {
      method: 'POST'
    })
    return pipelineStatus.value
  }

  return {
    researchOverview,
    sources,
    difficultyConfigs,
    difficultyAssessment,
    pipelineStatus,
    loading,
    error,
    fetchResearchOverview,
    fetchSources,
    addSource,
    deleteSource,
    fetchDifficultyConfigs,
    evaluateDifficulty,
    fetchCaseJobs,
    runGeneratePipeline
  }
})
