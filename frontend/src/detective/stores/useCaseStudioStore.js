import { defineStore } from 'pinia'
import { ref } from 'vue'
import { detectiveRequest } from '../detectiveApi.js'

export const useCaseStudioStore = defineStore('caseStudio', () => {
  const dashboard = ref(null)
  const dashboardLoading = ref(false)
  const dashboardError = ref('')

  const cases = ref([])
  const casesLoading = ref(false)
  const casesError = ref('')
  const filters = ref({
    contentType: '',
    difficulty: '',
    productionStatus: '',
    search: ''
  })

  const selectedCase = ref(null)
  const detailLoading = ref(false)
  const detailError = ref('')

  const auditLogs = ref([])
  const auditLoading = ref(false)

  const publishedCases = ref([])
  const publishedLoading = ref(false)
  const publishedError = ref('')

  async function fetchDashboard() {
    dashboardLoading.value = true
    dashboardError.value = ''
    try {
      dashboard.value = await detectiveRequest('/admin/dashboard')
    } catch (e) {
      dashboardError.value = e.message
    } finally {
      dashboardLoading.value = false
    }
  }

  async function fetchCases() {
    casesLoading.value = true
    casesError.value = ''
    try {
      const params = new URLSearchParams()
      if (filters.value.contentType) params.set('contentType', filters.value.contentType)
      if (filters.value.difficulty) params.set('difficulty', filters.value.difficulty)
      if (filters.value.productionStatus) params.set('productionStatus', filters.value.productionStatus)
      if (filters.value.search.trim()) params.set('search', filters.value.search.trim())
      const qs = params.toString()
      cases.value = await detectiveRequest(`/admin/cases${qs ? '?' + qs : ''}`)
    } catch (e) {
      casesError.value = e.message
    } finally {
      casesLoading.value = false
    }
  }

  async function selectCase(caseId) {
    detailLoading.value = true
    detailError.value = ''
    try {
      selectedCase.value = await detectiveRequest(`/admin/cases/${caseId}`)
      await fetchAuditLogs(caseId)
    } catch (e) {
      detailError.value = e.message
    } finally {
      detailLoading.value = false
    }
  }

  async function createCase(payload) {
    const created = await detectiveRequest('/admin/cases', {
      method: 'POST',
      body: JSON.stringify(payload)
    })
    selectedCase.value = created
    await Promise.all([fetchCases(), fetchDashboard()])
    if (created?.summary?.id) {
      await fetchAuditLogs(created.summary.id)
    }
    return created
  }

  async function updateCase(caseId, payload) {
    await detectiveRequest(`/admin/cases/${caseId}`, {
      method: 'PUT',
      body: JSON.stringify(payload)
    })
    await Promise.all([selectCase(caseId), fetchCases(), fetchDashboard()])
  }

  async function createNewVersion(caseId, payload) {
    const version = await detectiveRequest(`/admin/cases/${caseId}/versions`, {
      method: 'POST',
      body: JSON.stringify(payload)
    })
    await Promise.all([selectCase(caseId), fetchCases(), fetchDashboard()])
    return version
  }

  async function fetchAuditLogs(caseId) {
    auditLoading.value = true
    try {
      auditLogs.value = await detectiveRequest(`/admin/cases/${caseId}/audit-logs`)
    } catch {
      auditLogs.value = []
    } finally {
      auditLoading.value = false
    }
  }

  async function fetchPublishedCases() {
    publishedLoading.value = true
    publishedError.value = ''
    try {
      publishedCases.value = await detectiveRequest('/cases', { token: '' })
    } catch (e) {
      publishedError.value = e.message
    } finally {
      publishedLoading.value = false
    }
  }

  return {
    dashboard,
    dashboardLoading,
    dashboardError,
    cases,
    casesLoading,
    casesError,
    filters,
    selectedCase,
    detailLoading,
    detailError,
    auditLogs,
    auditLoading,
    publishedCases,
    publishedLoading,
    publishedError,
    fetchDashboard,
    fetchCases,
    selectCase,
    createCase,
    updateCase,
    createNewVersion,
    fetchAuditLogs,
    fetchPublishedCases
  }
})
