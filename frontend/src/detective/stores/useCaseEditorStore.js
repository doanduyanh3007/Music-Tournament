import { defineStore } from 'pinia'
import { ref } from 'vue'
import { detectiveRequest } from '../detectiveApi.js'

export const useCaseEditorStore = defineStore('caseEditor', () => {
  const loading = ref(false)
  const error = ref('')

  const characters = ref([])
  const relationships = ref([])
  const timelines = ref([])
  const hypotheses = ref([])
  const documents = ref([])
  const evidence = ref([])
  const evidenceGraph = ref({ nodes: [], edges: [] })
  const gameplay = ref({
    chapters: [],
    chapterDocuments: [],
    questions: [],
    challenges: [],
    endings: [],
    endingConditions: []
  })

  async function loadAllForCase(caseId, versionId = null) {
    if (!caseId) return
    loading.value = true
    error.value = ''
    const q = versionId ? `?versionId=${versionId}` : ''
    try {
      const [chars, rels, tls, hyps, docs, evds, graph, gp] = await Promise.all([
        detectiveRequest(`/admin/cases/${caseId}/characters${q}`),
        detectiveRequest(`/admin/cases/${caseId}/relationships${q}`),
        detectiveRequest(`/admin/cases/${caseId}/timelines${q}`),
        detectiveRequest(`/admin/cases/${caseId}/hypotheses${q}`),
        detectiveRequest(`/admin/cases/${caseId}/documents${q}`),
        detectiveRequest(`/admin/cases/${caseId}/evidence${q}`),
        detectiveRequest(`/admin/cases/${caseId}/evidence-graph${q}`),
        detectiveRequest(`/admin/cases/${caseId}/gameplay${q}`)
      ])
      characters.value = chars
      relationships.value = rels
      timelines.value = tls
      hypotheses.value = hyps
      documents.value = docs
      evidence.value = evds
      evidenceGraph.value = graph
      gameplay.value = gp
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }

  async function refreshGraph(caseId, versionId = null) {
    const q = versionId ? `?versionId=${versionId}` : ''
    evidenceGraph.value = await detectiveRequest(`/admin/cases/${caseId}/evidence-graph${q}`)
  }

  async function mutate(caseId, path, method, body, versionId = null) {
    const q = versionId ? `?versionId=${versionId}` : ''
    const res = await detectiveRequest(`/admin/cases/${caseId}${path}${q}`, {
      method,
      body: body !== undefined ? JSON.stringify(body) : undefined
    })
    await loadAllForCase(caseId, versionId)
    return res
  }

  return {
    loading,
    error,
    characters,
    relationships,
    timelines,
    hypotheses,
    documents,
    evidence,
    evidenceGraph,
    gameplay,
    loadAllForCase,
    refreshGraph,
    mutate
  }
})
