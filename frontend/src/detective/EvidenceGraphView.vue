<script setup>
import { computed, ref, watch } from 'vue'
import { useCaseEditorStore } from './stores/useCaseEditorStore.js'

const props = defineProps({
  selectedCase: { type: Object, default: null },
  isAdmin: { type: Boolean, default: false }
})

const editor = useCaseEditorStore()
const formError = ref('')
const selectedEdge = ref(null)

const caseId = computed(() => props.selectedCase?.summary?.id || null)
const versionId = computed(() => props.selectedCase?.summary?.currentVersionId || null)
const isEditable = computed(() => {
  const s = props.selectedCase?.summary?.productionStatus
  const currentVer = props.selectedCase?.versions?.find(v => v.id === versionId.value)
  return props.isAdmin && s !== 'PUBLISHED' && !currentVer?.immutable
})

const edgeForm = ref({
  sourceNodeType: 'EVIDENCE',
  sourceNodeCode: '',
  targetNodeType: 'HYPOTHESIS',
  targetNodeCode: '',
  relationType: 'SUPPORTS',
  rationale: '',
  proofDocCode: ''
})

watch(caseId, async id => {
  if (id) await editor.loadAllForCase(id, versionId.value)
}, { immediate: true })

const columnsOrder = ['DOCUMENT', 'EVIDENCE', 'EVENT', 'CHARACTER', 'HYPOTHESIS', 'ENDING']

const positionedNodes = computed(() => {
  const nodes = editor.evidenceGraph?.nodes || []
  const byType = new Map()
  columnsOrder.forEach(t => byType.set(t, []))
  nodes.forEach(n => {
    if (!byType.has(n.nodeType)) byType.set(n.nodeType, [])
    byType.get(n.nodeType).push(n)
  })

  const positioned = []
  columnsOrder.forEach((type, colIdx) => {
    const list = byType.get(type) || []
    list.forEach((node, rowIdx) => {
      positioned.push({
        ...node,
        x: 30 + colIdx * 190,
        y: 44 + rowIdx * 78
      })
    })
  })
  return positioned
})

const nodeCoordMap = computed(() => {
  const map = new Map()
  positionedNodes.value.forEach(n => map.set(n.nodeKey, n))
  return map
})

const svgHeight = computed(() => {
  const maxY = positionedNodes.value.reduce((acc, n) => Math.max(acc, n.y + 68), 320)
  return Math.max(340, maxY)
})

const renderedEdges = computed(() => {
  return (editor.evidenceGraph?.edges || []).map(edge => {
    const srcKey = `${edge.sourceNodeType}:${edge.sourceNodeCode}`
    const tgtKey = `${edge.targetNodeType}:${edge.targetNodeCode}`
    const src = nodeCoordMap.value.get(srcKey)
    const tgt = nodeCoordMap.value.get(tgtKey)
    return { ...edge, src, tgt }
  }).filter(e => e.src && e.tgt)
})

function edgeColor(type) {
  if (type === 'SUPPORTS') return '#10b981'
  if (type === 'CONTRADICTS' || type === 'REFUTES') return '#ef4444'
  if (type === 'DEPENDS_ON') return '#f59e0b'
  return '#60a5fa'
}

function nodesForType(type) {
  return (editor.evidenceGraph?.nodes || []).filter(n => n.nodeType === type)
}

async function addRelation() {
  formError.value = ''
  try {
    await editor.mutate(caseId.value, '/evidence-graph/relations', 'POST', edgeForm.value, versionId.value)
    edgeForm.value.rationale = ''
  } catch (e) {
    formError.value = e.message
  }
}

async function deleteRelation(id) {
  formError.value = ''
  try {
    await editor.mutate(caseId.value, `/evidence-graph/relations/${id}`, 'DELETE', undefined, versionId.value)
    if (selectedEdge.value?.id === id) selectedEdge.value = null
  } catch (e) {
    formError.value = e.message
  }
}
</script>

<template>
  <div>
    <div v-if="!selectedCase" class="ckat-empty">
      Chọn một hồ sơ trong <b>Case Library</b> để xem và biên tập Evidence Graph.
    </div>

    <template v-else>
      <div class="d-flex justify-content-between align-items-center mb-3 flex-wrap gap-2">
        <div>
          <h4 class="m-0">Evidence Graph — {{ selectedCase.summary.caseCode }}</h4>
          <small style="color:var(--ckat-muted);">
            {{ editor.evidenceGraph?.nodes?.length || 0 }} nodes · {{ editor.evidenceGraph?.edges?.length || 0 }} liên kết có chứng minh
          </small>
        </div>
        <button class="ckat-btn" @click="editor.refreshGraph(caseId, versionId)">↻ Làm mới đồ thị</button>
      </div>

      <div v-if="formError" class="ckat-alert error">{{ formError }}</div>

      <!-- Create Relation Form -->
      <form v-if="isEditable" @submit.prevent="addRelation" class="ckat-card row g-2 mb-3">
        <b class="col-12">Tạo liên kết suy luận mới</b>
        <div class="col-6 col-md-2">
          <select v-model="edgeForm.sourceNodeType" class="ckat-select" @change="edgeForm.sourceNodeCode = ''">
            <option v-for="t in columnsOrder" :key="t" :value="t">{{ t }}</option>
          </select>
        </div>
        <div class="col-6 col-md-2">
          <select v-model="edgeForm.sourceNodeCode" class="ckat-select" required>
            <option value="">-- Nguồn --</option>
            <option v-for="n in nodesForType(edgeForm.sourceNodeType)" :key="n.nodeCode" :value="n.nodeCode">{{ n.nodeCode }} - {{ n.label }}</option>
          </select>
        </div>
        <div class="col-12 col-md-2">
          <select v-model="edgeForm.relationType" class="ckat-select">
            <option value="SUPPORTS">SUPPORTS</option>
            <option value="CONTRADICTS">CONTRADICTS</option>
            <option value="REFUTES">REFUTES</option>
            <option value="DEPENDS_ON">DEPENDS_ON</option>
            <option value="CONNECTS_TO">CONNECTS_TO</option>
          </select>
        </div>
        <div class="col-6 col-md-2">
          <select v-model="edgeForm.targetNodeType" class="ckat-select" @change="edgeForm.targetNodeCode = ''">
            <option v-for="t in columnsOrder" :key="t" :value="t">{{ t }}</option>
          </select>
        </div>
        <div class="col-6 col-md-2">
          <select v-model="edgeForm.targetNodeCode" class="ckat-select" required>
            <option value="">-- Đích --</option>
            <option v-for="n in nodesForType(edgeForm.targetNodeType)" :key="n.nodeCode" :value="n.nodeCode">{{ n.nodeCode }} - {{ n.label }}</option>
          </select>
        </div>
        <div class="col-12 col-md-2">
          <select v-model="edgeForm.proofDocCode" class="ckat-select" required>
            <option value="">-- Doc chứng minh * --</option>
            <option v-for="d in editor.documents" :key="d.docCode" :value="d.docCode">{{ d.docCode }}</option>
          </select>
        </div>
        <div class="col-12 col-md-10">
          <input v-model="edgeForm.rationale" class="ckat-input" required placeholder="Lý do logic của liên kết *">
        </div>
        <div class="col-12 col-md-2">
          <button type="submit" class="ckat-btn ckat-btn-crimson w-100">＋ Liên kết</button>
        </div>
      </form>

      <!-- Visual SVG Graph -->
      <div class="ckat-card mb-3" style="overflow-x:auto;">
        <div v-if="!positionedNodes.length" class="ckat-empty">
          Chưa có node nào. Hãy thêm Tài liệu, Bằng chứng, Nhân vật hoặc Giả thuyết trong Story Builder.
        </div>
        <svg v-else :width="1170" :height="svgHeight" style="display:block;min-width:1120px;">
          <!-- Column Headers -->
          <text v-for="(col, idx) in columnsOrder" :key="col" :x="30 + idx * 190" y="22" fill="#939bb0" font-size="11" font-weight="700">
            {{ col }}
          </text>

          <!-- Edges -->
          <g v-for="e in renderedEdges" :key="'edge-'+e.id" style="cursor:pointer;" @click="selectedEdge = e">
            <path
              :d="`M ${e.src.x + 150} ${e.src.y + 24} C ${e.src.x + 180} ${e.src.y + 24}, ${e.tgt.x - 30} ${e.tgt.y + 24}, ${e.tgt.x} ${e.tgt.y + 24}`"
              fill="none"
              :stroke="edgeColor(e.relationType)"
              :stroke-width="selectedEdge?.id === e.id ? 3 : 1.8"
              stroke-opacity="0.8"
            />
          </g>

          <!-- Nodes -->
          <g v-for="n in positionedNodes" :key="n.nodeKey" :transform="`translate(${n.x}, ${n.y})`">
            <rect width="150" height="48" rx="6" fill="#181b23" stroke="#33394a" />
            <text x="8" y="18" fill="#fca5a5" font-size="10" font-weight="700">{{ n.nodeCode }}</text>
            <text x="8" y="34" fill="#e6e8ef" font-size="11">{{ (n.label || '').slice(0, 18) }}</text>
          </g>
        </svg>
      </div>

      <!-- Edge List -->
      <div class="ckat-card p-0 ckat-table-wrap">
        <table class="ckat-table">
          <thead><tr><th>Nguồn</th><th>Quan hệ</th><th>Đích</th><th>Lý do</th><th>Tài liệu chứng minh</th><th></th></tr></thead>
          <tbody>
            <tr v-if="!renderedEdges.length"><td colspan="6" class="text-center" style="color:var(--ckat-muted);">Chưa có liên kết nào trên Evidence Graph.</td></tr>
            <tr v-for="e in renderedEdges" :key="e.id" @click="selectedEdge = e">
              <td><code>{{ e.sourceNodeType }}:{{ e.sourceNodeCode }}</code></td>
              <td><span class="ckat-badge" :style="{ borderColor: edgeColor(e.relationType) }">{{ e.relationType }}</span></td>
              <td><code>{{ e.targetNodeType }}:{{ e.targetNodeCode }}</code></td>
              <td>{{ e.rationale }}</td>
              <td><code>{{ e.proofDocCode }}</code></td>
              <td><button v-if="isEditable" class="ckat-btn" @click.stop="deleteRelation(e.id)">Xóa</button></td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>
