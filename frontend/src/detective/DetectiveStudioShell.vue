<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useDetectiveAuthStore } from './stores/useDetectiveAuthStore.js'
import { useCaseStudioStore } from './stores/useCaseStudioStore.js'
import { useDetectiveAudio } from './audio/AudioManager.js'
import DetectiveAudioSettings from './audio/DetectiveAudioSettings.vue'
import CaseStoryBuilderView from './CaseStoryBuilderView.vue'
import EvidenceGraphView from './EvidenceGraphView.vue'
import ResearchCenterView from './ResearchCenterView.vue'
import AiProductionView from './AiProductionView.vue'
import ValidationLabView from './ValidationLabView.vue'
import PlaytestLabView from './PlaytestLabView.vue'
import ReviewQueueView from './ReviewQueueView.vue'
import ReleaseManagerView from './ReleaseManagerView.vue'
import './detective.css'

const auth = useDetectiveAuthStore()
const studio = useCaseStudioStore()
const audio = useDetectiveAudio()
const audioSettingsOpen = ref(false)

const activeSection = ref('dashboard')
const loginIdentifier = ref('')
const loginPassword = ref('')
const loginBusy = ref(false)
const actionError = ref('')
const actionNotice = ref('')

// Create Case Form
const showCreateForm = ref(false)
const createSubmitting = ref(false)
const newCase = ref({
  caseCode: '',
  title: '',
  publicDescription: '',
  contentType: 'ORIGINAL_MYSTERY',
  difficulty: 'NORMAL',
  chapterCount: 2,
  suspectCount: 4,
  endingCount: 2,
  sources: [
    {
      sourceTitle: '',
      sourceUrl: '',
      authorOrAgency: '',
      publishedDate: '',
      licenseNote: '',
      usedInformationSummary: ''
    }
  ]
})

// New Version Form
const versionModalOpen = ref(false)
const versionForm = ref({
  majorUpdate: false,
  versionTag: '',
  changeReason: '',
  changeSummary: ''
})

const sidebarItems = [
  { id: 'dashboard', label: 'Dashboard', phase: 'P1' },
  { id: 'cases', label: 'Case Library', phase: 'P1' },
  { id: 'research', label: 'Research Center', phase: 'P2-3' },
  { id: 'ai', label: 'AI Production', phase: 'P3' },
  { id: 'story', label: 'Story Builder', phase: 'P2' },
  { id: 'graph', label: 'Evidence Graph', phase: 'P2' },
  { id: 'validation', label: 'Validation Lab', phase: 'P4' },
  { id: 'playtest', label: 'Playtest Lab', phase: 'P4' },
  { id: 'review', label: 'Review Queue', phase: 'P4' },
  { id: 'release', label: 'Release Manager', phase: 'P5' },
  { id: 'versions', label: 'Version History', phase: 'P1' },
  { id: 'settings', label: 'Settings', phase: 'P1' }
]

const difficultyRows = computed(() => {
  const counts = studio.dashboard?.difficultyCounts || {}
  const total = studio.dashboard?.totalCases || 0
  const targets = { EASY: 20, NORMAL: 40, HARD: 30, EXPERT: 10 }
  return ['EASY', 'NORMAL', 'HARD', 'EXPERT'].map(key => {
    const count = counts[key] || 0
    const actualPct = total > 0 ? Math.round((count * 1000) / total) / 10 : 0
    return { key, count, actualPct, targetPct: targets[key] }
  })
})

onMounted(async () => {
  const ok = await auth.restoreSession()
  if (ok && auth.user?.username) {
    audio.loadSettingsForPlayer(`studio_${auth.user.username}`)
  }
  audio.setZone(audio.AUDIO_ZONES.LOBBY)
  if (ok && auth.isStudioMember) {
    await Promise.all([studio.fetchDashboard(), studio.fetchCases()])
  }
})

onUnmounted(() => {
  audio.stopAllBackground()
})

async function handleLogin() {
  actionError.value = ''
  loginBusy.value = true
  try {
    await auth.login(loginIdentifier.value, loginPassword.value)
    loginPassword.value = ''
    if (auth.isStudioMember) {
      await Promise.all([studio.fetchDashboard(), studio.fetchCases()])
    }
  } catch (e) {
    actionError.value = e.message || 'Đăng nhập thất bại.'
  } finally {
    loginBusy.value = false
  }
}

function addSourceRow() {
  newCase.value.sources.push({
    sourceTitle: '',
    sourceUrl: '',
    authorOrAgency: '',
    publishedDate: '',
    licenseNote: '',
    usedInformationSummary: ''
  })
}

function removeSourceRow(index) {
  if (newCase.value.sources.length > 1) {
    newCase.value.sources.splice(index, 1)
  }
}

async function submitCreateCase() {
  actionError.value = ''
  actionNotice.value = ''
  createSubmitting.value = true
  try {
    const payload = {
      caseCode: newCase.value.caseCode.trim() || null,
      title: newCase.value.title.trim(),
      publicDescription: newCase.value.publicDescription.trim(),
      contentType: newCase.value.contentType,
      difficulty: newCase.value.difficulty,
      chapterCount: Number(newCase.value.chapterCount) || 1,
      suspectCount: Number(newCase.value.suspectCount) || 3,
      endingCount: Number(newCase.value.endingCount) || 2,
      sources: newCase.value.contentType === 'HISTORICAL_INSPIRATION'
        ? newCase.value.sources
        : []
    }
    const created = await studio.createCase(payload)
    actionNotice.value = `Đã tạo hồ sơ ${created.summary.caseCode} (v${created.summary.currentVersionNumber}).`
    showCreateForm.value = false
    newCase.value.caseCode = ''
    newCase.value.title = ''
    newCase.value.publicDescription = ''
    activeSection.value = 'cases'
  } catch (e) {
    actionError.value = e.message
  } finally {
    createSubmitting.value = false
  }
}

async function openCaseDetail(caseId) {
  actionError.value = ''
  await studio.selectCase(caseId)
}

async function submitNewVersion() {
  if (!studio.selectedCase?.summary?.id) return
  actionError.value = ''
  actionNotice.value = ''
  try {
    const v = await studio.createNewVersion(studio.selectedCase.summary.id, versionForm.value)
    actionNotice.value = `Đã tạo phiên bản v${v.versionNumber}.`
    versionModalOpen.value = false
    versionForm.value = { majorUpdate: false, versionTag: '', changeReason: '', changeSummary: '' }
  } catch (e) {
    actionError.value = e.message
  }
}

function formatTime(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('vi-VN')
}
</script>

<template>
  <div class="ckat-studio">
    <header class="ckat-header">
      <div class="ckat-brand">
        <div class="ckat-crest">CK</div>
        <div>
          <h3>CkaT Detective — Case Studio</h3>
          <small>Production, Validation & Blind-Safe Release Management</small>
        </div>
      </div>

      <div class="d-flex align-items-center gap-2 flex-wrap">
        <button class="ckat-btn" title="Cài đặt âm thanh" @click="audioSettingsOpen = true; audio.playSfx('modal_open')">
          {{ audio.settings.value.muted ? '🔇 Âm thanh' : '🔊 Âm thanh' }}
        </button>
        <span class="ckat-badge crimson">Blind Developer Mode: ON</span>
        <template v-if="auth.isAuthenticated">
          <span class="ckat-badge">{{ auth.user.displayName }} · {{ auth.user.role }}</span>
          <button class="ckat-btn" @click="audio.playSfx('ui_click'); auth.logout()">Đăng xuất Studio</button>
        </template>
      </div>
    </header>

    <!-- AUTH GATE -->
    <div v-if="!auth.isAuthenticated || !auth.isStudioMember" class="p-4">
      <div class="row justify-content-center">
        <div class="col-12 col-md-7 col-lg-5">
          <div class="ckat-card">
            <h4 class="mb-2" style="color:#f3f4f6;">Đăng nhập Case Studio</h4>
            <p class="mb-3" style="color:var(--ckat-muted);font-size:13px;">
              Khu vực quản trị nội dung tách biệt hoàn toàn với Sealed Vault. Tài khoản Studio (`ADMIN` / `REVIEWER`) không có quyền đọc đáp án bí mật.
            </p>
            <div v-if="auth.isAuthenticated && !auth.isStudioMember" class="ckat-alert error">
              Tài khoản <b>{{ auth.user.username }}</b> ({{ auth.user.role }}) không có quyền truy cập Case Studio.
            </div>
            <div v-if="actionError || auth.error" class="ckat-alert error">
              {{ actionError || auth.error }}
            </div>
            <form @submit.prevent="handleLogin" class="d-flex flex-column gap-3">
              <div>
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Username hoặc Email</label>
                <input v-model="loginIdentifier" class="ckat-input" placeholder="studio-admin" required autocomplete="username">
              </div>
              <div>
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Mật khẩu</label>
                <input v-model="loginPassword" type="password" class="ckat-input" placeholder="••••••••" required autocomplete="current-password">
              </div>
              <button type="submit" class="ckat-btn ckat-btn-crimson" :disabled="loginBusy">
                {{ loginBusy ? 'Đang xác thực...' : 'Đăng nhập Case Studio' }}
              </button>
            </form>
          </div>
        </div>
      </div>
    </div>

    <!-- STUDIO WORKSPACE -->
    <div v-else class="ckat-body">
      <aside class="ckat-sidebar">
        <button
          v-for="item in sidebarItems"
          :key="item.id"
          class="ckat-nav-btn"
          :class="{ active: activeSection === item.id }"
          @click="activeSection = item.id; audio.playSfx('tab_switch')"
        >
          <span>{{ item.label }}</span>
          <span class="ckat-phase-tag">{{ item.phase }}</span>
        </button>
      </aside>

      <main class="ckat-main">
        <div v-if="actionError" class="ckat-alert error">{{ actionError }}</div>
        <div v-if="actionNotice" class="ckat-alert info">{{ actionNotice }}</div>

        <!-- 1. DASHBOARD -->
        <section v-if="activeSection === 'dashboard'">
          <div class="d-flex justify-content-between align-items-center mb-3 flex-wrap gap-2">
            <div>
              <h4 class="m-0">Tổng quan sản xuất</h4>
              <small style="color:var(--ckat-muted);">Theo dõi tỷ lệ 70/30, phân bố độ khó và trạng thái kiểm định.</small>
            </div>
            <button class="ckat-btn" :disabled="studio.dashboardLoading" @click="studio.fetchDashboard()">↻ Làm mới</button>
          </div>

          <div v-if="studio.dashboardError" class="ckat-alert error">{{ studio.dashboardError }}</div>
          <div v-else-if="studio.dashboardLoading && !studio.dashboard" class="ckat-empty">Đang tải số liệu Dashboard...</div>
          <template v-else-if="studio.dashboard">
            <div class="row g-3 mb-3">
              <div class="col-6 col-lg-3">
                <div class="ckat-stat-card">
                  <div class="ckat-stat-label">Tổng số vụ án</div>
                  <div class="ckat-stat-value">{{ studio.dashboard.totalCases }}</div>
                </div>
              </div>
              <div class="col-6 col-lg-3">
                <div class="ckat-stat-card">
                  <div class="ckat-stat-label">Đang sản xuất</div>
                  <div class="ckat-stat-value">{{ studio.dashboard.inProductionCount }}</div>
                </div>
              </div>
              <div class="col-6 col-lg-3">
                <div class="ckat-stat-card">
                  <div class="ckat-stat-label">AI Jobs đang chạy</div>
                  <div class="ckat-stat-value">{{ studio.dashboard.runningJobsCount }}</div>
                </div>
              </div>
              <div class="col-6 col-lg-3">
                <div class="ckat-stat-card">
                  <div class="ckat-stat-label">Hồ sơ lỗi / Chờ duyệt / Phát hành</div>
                  <div class="ckat-stat-value" style="font-size:20px;">
                    {{ studio.dashboard.failedCasesCount }} / {{ studio.dashboard.pendingReviewCount }} / {{ studio.dashboard.publishedCount }}
                  </div>
                </div>
              </div>
            </div>

            <div class="row g-3">
              <div class="col-12 col-lg-6">
                <div class="ckat-card h-100">
                  <div class="d-flex justify-content-between mb-2">
                    <b>Cơ cấu nguồn nội dung (Mục tiêu 70% / 30%)</b>
                    <span class="ckat-badge">{{ studio.dashboard.originalRatioPercent }}% / {{ studio.dashboard.historicalRatioPercent }}%</span>
                  </div>
                  <div class="ckat-progress-track mb-2">
                    <div :style="{ width: studio.dashboard.originalRatioPercent + '%', background: '#b91c1c' }"></div>
                    <div :style="{ width: studio.dashboard.historicalRatioPercent + '%', background: '#d97706' }"></div>
                  </div>
                  <div class="d-flex justify-content-between" style="font-size:12px;color:var(--ckat-muted);">
                    <span>Original Mystery: {{ studio.dashboard.originalCount }}</span>
                    <span>Historical Inspiration: {{ studio.dashboard.historicalCount }}</span>
                  </div>
                </div>
              </div>

              <div class="col-12 col-lg-6">
                <div class="ckat-card h-100">
                  <b class="d-block mb-2">Phân bố độ khó (Mục tiêu 20 / 40 / 30 / 10%)</b>
                  <div class="d-flex flex-column gap-2">
                    <div v-for="row in difficultyRows" :key="row.key" class="d-flex align-items-center gap-2">
                      <span style="width:70px;font-size:12px;">{{ row.key }}</span>
                      <div class="ckat-progress-track flex-grow-1">
                        <div :style="{ width: row.actualPct + '%', background: '#dc2626' }"></div>
                      </div>
                      <span style="width:110px;text-align:right;font-size:12px;color:var(--ckat-muted);">
                        {{ row.count }} ({{ row.actualPct }}% / {{ row.targetPct }}%)
                      </span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </template>
        </section>

        <!-- 2. CASE LIBRARY -->
        <section v-else-if="activeSection === 'cases'">
          <div class="d-flex justify-content-between align-items-center mb-3 flex-wrap gap-2">
            <div>
              <h4 class="m-0">Case Library</h4>
              <small style="color:var(--ckat-muted);">Quản lý hồ sơ vụ án (chỉ hiển thị thông tin công khai, không spoiler).</small>
            </div>
            <button v-if="auth.isAdmin" class="ckat-btn ckat-btn-crimson" @click="showCreateForm = !showCreateForm">
              {{ showCreateForm ? '✕ Đóng form' : '＋ Tạo hồ sơ mới' }}
            </button>
          </div>

          <!-- Create Case Panel -->
          <div v-if="showCreateForm && auth.isAdmin" class="ckat-card mb-3">
            <h5 class="mb-3">Khởi tạo hồ sơ vụ án mới (v1.0)</h5>
            <form @submit.prevent="submitCreateCase" class="row g-3">
              <div class="col-12 col-md-4">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Case Code (để trống để tự sinh)</label>
                <input v-model="newCase.caseCode" class="ckat-input" placeholder="CKAT-0001">
              </div>
              <div class="col-12 col-md-8">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Tên vụ án *</label>
                <input v-model="newCase.title" class="ckat-input" required placeholder="Vụ án Phòng Kín Nhà Hát Cổ">
              </div>
              <div class="col-12">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Mô tả công khai (không spoiler) *</label>
                <textarea v-model="newCase.publicDescription" rows="2" class="ckat-textarea" required placeholder="Bối cảnh mở đầu dành cho người chơi và đội duyệt..."></textarea>
              </div>
              <div class="col-6 col-md-3">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Content Type</label>
                <select v-model="newCase.contentType" class="ckat-select">
                  <option value="ORIGINAL_MYSTERY">Original Mystery (70%)</option>
                  <option value="HISTORICAL_INSPIRATION">Historical Inspiration (30%)</option>
                </select>
              </div>
              <div class="col-6 col-md-3">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Difficulty</label>
                <select v-model="newCase.difficulty" class="ckat-select">
                  <option value="EASY">EASY</option>
                  <option value="NORMAL">NORMAL</option>
                  <option value="HARD">HARD</option>
                  <option value="EXPERT">EXPERT</option>
                </select>
              </div>
              <div class="col-4 col-md-2">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Chặng</label>
                <input v-model.number="newCase.chapterCount" type="number" min="1" max="20" class="ckat-input">
              </div>
              <div class="col-4 col-md-2">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Nghi phạm</label>
                <input v-model.number="newCase.suspectCount" type="number" min="1" max="20" class="ckat-input">
              </div>
              <div class="col-4 col-md-2">
                <label class="d-block mb-1" style="font-size:12px;color:var(--ckat-muted);">Ending</label>
                <input v-model.number="newCase.endingCount" type="number" min="1" max="10" class="ckat-input">
              </div>

              <!-- Historical Sources -->
              <div v-if="newCase.contentType === 'HISTORICAL_INSPIRATION'" class="col-12">
                <div class="ckat-card" style="background:#0e1016;">
                  <div class="d-flex justify-content-between align-items-center mb-2">
                    <b>Nguồn tham khảo công khai (Bắt buộc cho Historical Inspiration)</b>
                    <button type="button" class="ckat-btn" @click="addSourceRow">＋ Thêm nguồn</button>
                  </div>
                  <div v-for="(src, idx) in newCase.sources" :key="idx" class="row g-2 mb-2 pb-2" style="border-bottom:1px solid var(--ckat-border);">
                    <div class="col-12 col-md-4"><input v-model="src.sourceTitle" class="ckat-input" placeholder="Tiêu đề tài liệu / hồ sơ *" required></div>
                    <div class="col-12 col-md-4"><input v-model="src.sourceUrl" class="ckat-input" placeholder="URL nguồn công khai *" required></div>
                    <div class="col-12 col-md-4"><input v-model="src.authorOrAgency" class="ckat-input" placeholder="Tác giả / Cơ quan phát hành *" required></div>
                    <div class="col-6 col-md-3"><input v-model="src.publishedDate" class="ckat-input" placeholder="Thời điểm xuất bản"></div>
                    <div class="col-6 col-md-3"><input v-model="src.licenseNote" class="ckat-input" placeholder="Bản quyền / Công khai"></div>
                    <div class="col-10 col-md-5"><input v-model="src.usedInformationSummary" class="ckat-input" placeholder="Thông tin đã sử dụng *" required></div>
                    <div class="col-2 col-md-1">
                      <button type="button" class="ckat-btn w-100" :disabled="newCase.sources.length <= 1" @click="removeSourceRow(idx)">✕</button>
                    </div>
                  </div>
                </div>
              </div>

              <div class="col-12 d-flex justify-content-end gap-2">
                <button type="button" class="ckat-btn" @click="showCreateForm = false">Hủy</button>
                <button type="submit" class="ckat-btn ckat-btn-crimson" :disabled="createSubmitting">
                  {{ createSubmitting ? 'Đang lưu...' : 'Lưu hồ sơ' }}
                </button>
              </div>
            </form>
          </div>

          <!-- Filter Bar -->
          <div class="ckat-card mb-3">
            <div class="row g-2 align-items-end">
              <div class="col-12 col-md-4">
                <input v-model="studio.filters.search" class="ckat-input" placeholder="Tìm theo Case Code hoặc tiêu đề..." @keyup.enter="studio.fetchCases()">
              </div>
              <div class="col-6 col-md-2">
                <select v-model="studio.filters.contentType" class="ckat-select" @change="studio.fetchCases()">
                  <option value="">Tất cả loại</option>
                  <option value="ORIGINAL_MYSTERY">Original</option>
                  <option value="HISTORICAL_INSPIRATION">Historical</option>
                </select>
              </div>
              <div class="col-6 col-md-2">
                <select v-model="studio.filters.difficulty" class="ckat-select" @change="studio.fetchCases()">
                  <option value="">Tất cả độ khó</option>
                  <option value="EASY">EASY</option>
                  <option value="NORMAL">NORMAL</option>
                  <option value="HARD">HARD</option>
                  <option value="EXPERT">EXPERT</option>
                </select>
              </div>
              <div class="col-6 col-md-2">
                <select v-model="studio.filters.productionStatus" class="ckat-select" @change="studio.fetchCases()">
                  <option value="">Tất cả trạng thái</option>
                  <option value="DRAFT">DRAFT</option>
                  <option value="READY_FOR_REVIEW">READY_FOR_REVIEW</option>
                  <option value="APPROVED">APPROVED</option>
                  <option value="PUBLISHED">PUBLISHED</option>
                </select>
              </div>
              <div class="col-6 col-md-2">
                <button class="ckat-btn w-100" @click="studio.fetchCases()">Lọc hồ sơ</button>
              </div>
            </div>
          </div>

          <!-- Case Table -->
          <div v-if="studio.casesError" class="ckat-alert error">{{ studio.casesError }}</div>
          <div v-else-if="studio.casesLoading" class="ckat-empty">Đang tải danh sách vụ án...</div>
          <div v-else-if="!studio.cases.length" class="ckat-empty">
            Chưa có hồ sơ vụ án nào. Bấm <b>＋ Tạo hồ sơ mới</b> để bắt đầu.
          </div>
          <div v-else class="ckat-card p-0 ckat-table-wrap mb-3">
            <table class="ckat-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Tiêu đề</th>
                  <th>Loại</th>
                  <th>Độ khó</th>
                  <th>Cấu trúc</th>
                  <th>Version</th>
                  <th>Production</th>
                  <th>Validation</th>
                  <th>Publication</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="c in studio.cases" :key="c.id">
                  <td><code>{{ c.caseCode }}</code></td>
                  <td><b>{{ c.title }}</b></td>
                  <td><span class="ckat-badge" :class="c.contentType === 'HISTORICAL_INSPIRATION' ? 'amber' : 'crimson'">{{ c.contentType === 'HISTORICAL_INSPIRATION' ? 'Historical' : 'Original' }}</span></td>
                  <td>{{ c.difficulty }}</td>
                  <td>{{ c.chapterCount }} chặng · {{ c.suspectCount }} NP · {{ c.endingCount }} End</td>
                  <td>v{{ c.currentVersionNumber }}</td>
                  <td><span class="ckat-badge">{{ c.productionStatus }}</span></td>
                  <td><span class="ckat-badge">{{ c.validationStatus }}</span></td>
                  <td><span class="ckat-badge" :class="c.publicationStatus === 'PUBLISHED' ? 'emerald' : ''">{{ c.publicationStatus }}</span></td>
                  <td><button class="ckat-btn" @click="openCaseDetail(c.id)">Chi tiết</button></td>
                </tr>
              </tbody>
            </table>
          </div>

          <!-- Selected Case Detail -->
          <div v-if="studio.selectedCase" class="ckat-card">
            <div class="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-3">
              <div>
                <span class="ckat-badge crimson me-2">{{ studio.selectedCase.summary.caseCode }}</span>
                <b style="font-size:16px;">{{ studio.selectedCase.summary.title }}</b>
                <p class="mt-2 mb-0" style="color:var(--ckat-muted);">{{ studio.selectedCase.summary.publicDescription }}</p>
              </div>
              <div class="d-flex gap-2 flex-wrap">
                <button class="ckat-btn ckat-btn-crimson" @click="activeSection = 'story'">Mở Story Builder</button>
                <button class="ckat-btn" @click="activeSection = 'graph'">Mở Evidence Graph</button>
                <button v-if="auth.isAdmin" class="ckat-btn" @click="versionModalOpen = !versionModalOpen">＋ Tạo phiên bản mới</button>
                <button class="ckat-btn" @click="activeSection = 'versions'">Lịch sử phiên bản</button>
              </div>
            </div>

            <div class="row g-3">
              <div class="col-12 col-md-6">
                <div class="ckat-card" style="background:#0e1016;">
                  <b class="d-block mb-2">Trạng thái Sealed Vault (Non-Spoiler)</b>
                  <div class="d-flex flex-wrap gap-2">
                    <span class="ckat-badge crimson">Blind Mode: {{ studio.selectedCase.sealedStatus.blindModeEnabled ? 'BẬT' : 'TẮT' }}</span>
                    <span class="ckat-badge">Solution: {{ studio.selectedCase.sealedStatus.hasSolution ? 'Đã niêm phong' : 'Chưa có' }}</span>
                    <span class="ckat-badge">Master Timeline: {{ studio.selectedCase.sealedStatus.hasMasterTimeline ? 'Đã niêm phong' : 'Chưa có' }}</span>
                    <span class="ckat-badge">Ending Rules: {{ studio.selectedCase.sealedStatus.endingConditionCount }}</span>
                  </div>
                </div>
              </div>
              <div class="col-12 col-md-6">
                <div class="ckat-card" style="background:#0e1016;">
                  <b class="d-block mb-2">Nguồn tham khảo ({{ studio.selectedCase.sources.length }})</b>
                  <p v-if="!studio.selectedCase.sources.length" class="m-0" style="color:var(--ckat-muted);font-size:12px;">
                    Không có nguồn tham khảo (Original Mystery).
                  </p>
                  <ul v-else class="m-0 ps-3" style="font-size:12px;">
                    <li v-for="s in studio.selectedCase.sources" :key="s.id">
                      <b>{{ s.sourceTitle }}</b> ({{ s.authorOrAgency }}) — <a :href="s.sourceUrl" target="_blank" rel="noopener noreferrer" style="color:#fca5a5;">Link</a>
                    </li>
                  </ul>
                </div>
              </div>
            </div>

            <!-- Create Version Inline Form -->
            <form v-if="versionModalOpen && auth.isAdmin" @submit.prevent="submitNewVersion" class="ckat-card mt-3" style="background:#0e1016;">
              <b class="d-block mb-2">Tạo phiên bản mới từ v{{ studio.selectedCase.summary.currentVersionNumber }}</b>
              <div class="row g-2">
                <div class="col-12 col-md-3">
                  <label class="d-flex align-items-center gap-2" style="font-size:13px;">
                    <input type="checkbox" v-model="versionForm.majorUpdate"> Major Update (x.0)
                  </label>
                </div>
                <div class="col-12 col-md-3">
                  <input v-model="versionForm.versionTag" class="ckat-input" placeholder="Tag (vd: Bug Fix)">
                </div>
                <div class="col-12 col-md-6">
                  <input v-model="versionForm.changeReason" class="ckat-input" required placeholder="Lý do tạo phiên bản mới *">
                </div>
                <div class="col-12">
                  <input v-model="versionForm.changeSummary" class="ckat-input" placeholder="Tóm tắt thay đổi">
                </div>
                <div class="col-12 d-flex justify-content-end gap-2">
                  <button type="button" class="ckat-btn" @click="versionModalOpen = false">Hủy</button>
                  <button type="submit" class="ckat-btn ckat-btn-crimson">Tạo Version</button>
                </div>
              </div>
            </form>
          </div>
        </section>

        <!-- RESEARCH CENTER (PHASE 3) -->
        <section v-else-if="activeSection === 'research'">
          <ResearchCenterView :selected-case="studio.selectedCase" :is-admin="auth.isAdmin" />
        </section>

        <!-- AI PRODUCTION (PHASE 3) -->
        <section v-else-if="activeSection === 'ai'">
          <AiProductionView :selected-case="studio.selectedCase" :is-admin="auth.isAdmin" />
        </section>

        <!-- STORY BUILDER (PHASE 2) -->
        <section v-else-if="activeSection === 'story'">
          <CaseStoryBuilderView :selected-case="studio.selectedCase" :is-admin="auth.isAdmin" />
        </section>

        <!-- EVIDENCE GRAPH (PHASE 2) -->
        <section v-else-if="activeSection === 'graph'">
          <EvidenceGraphView :selected-case="studio.selectedCase" :is-admin="auth.isAdmin" />
        </section>

        <!-- VALIDATION LAB (PHASE 4) -->
        <section v-else-if="activeSection === 'validation'">
          <ValidationLabView :selected-case="studio.selectedCase" :is-admin="auth.isAdmin" />
        </section>

        <!-- PLAYTEST LAB (PHASE 4) -->
        <section v-else-if="activeSection === 'playtest'">
          <PlaytestLabView :selected-case="studio.selectedCase" :is-admin="auth.isAdmin" />
        </section>

        <!-- REVIEW QUEUE (PHASE 4) -->
        <section v-else-if="activeSection === 'review'">
          <ReviewQueueView />
        </section>

        <!-- RELEASE MANAGER (PHASE 5) -->
        <section v-else-if="activeSection === 'release'">
          <ReleaseManagerView :is-admin="auth.isAdmin" />
        </section>

        <!-- 3. VERSION HISTORY -->
        <section v-else-if="activeSection === 'versions'">
          <h4 class="mb-3">Version History & Audit Trail</h4>
          <div v-if="!studio.selectedCase" class="ckat-empty">
            Hãy chọn một hồ sơ trong <b>Case Library</b> để xem lịch sử phiên bản và audit logs.
          </div>
          <template v-else>
            <div class="ckat-card mb-3">
              <b class="d-block mb-2">Các phiên bản của {{ studio.selectedCase.summary.caseCode }} — {{ studio.selectedCase.summary.title }}</b>
              <div class="ckat-table-wrap">
                <table class="ckat-table">
                  <thead>
                    <tr>
                      <th>Version</th>
                      <th>Tag</th>
                      <th>Status</th>
                      <th>Lý do</th>
                      <th>Người tạo</th>
                      <th>Khóa bất biến</th>
                      <th>Thời gian</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="v in studio.selectedCase.versions" :key="v.id">
                      <td><b>v{{ v.versionNumber }}</b></td>
                      <td>{{ v.versionTag }}</td>
                      <td><span class="ckat-badge">{{ v.status }}</span></td>
                      <td>{{ v.changeReason }}</td>
                      <td>{{ v.createdBy }}</td>
                      <td>{{ v.immutable ? '🔒 Locked' : 'Editable' }}</td>
                      <td>{{ formatTime(v.createdAt) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>

            <div class="ckat-card">
              <b class="d-block mb-2">Audit Log ({{ studio.auditLogs.length }})</b>
              <div v-if="!studio.auditLogs.length" class="ckat-empty">Chưa có log nào.</div>
              <div v-else class="ckat-table-wrap">
                <table class="ckat-table">
                  <thead>
                    <tr>
                      <th>Thời gian</th>
                      <th>Actor</th>
                      <th>Role</th>
                      <th>Action</th>
                      <th>Target</th>
                      <th>Sealed</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="log in studio.auditLogs" :key="log.id">
                      <td>{{ formatTime(log.createdAt) }}</td>
                      <td>{{ log.actor }}</td>
                      <td>{{ log.actorRole }}</td>
                      <td><code>{{ log.action }}</code></td>
                      <td>{{ log.targetResource }}</td>
                      <td><span v-if="log.sealedAccess" class="ckat-badge crimson">SEALED</span><span v-else>Public</span></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </template>
        </section>

        <!-- 4. SETTINGS -->
        <section v-else-if="activeSection === 'settings'">
          <h4 class="mb-3">System Settings (Phase 1 Security & Architecture)</h4>
          <div class="ckat-card">
            <ul class="m-0 ps-3 d-flex flex-column gap-2" style="color:var(--ckat-muted);">
              <li><b style="color:var(--ckat-text);">Blind Developer Mode:</b> Đáp án vụ án (`sealed_*`) được mã hóa AES-256-GCM qua `DETECTIVE_SEALED_KEY` và tách khỏi API Admin/Review/Player.</li>
              <li><b style="color:var(--ckat-text);">Internal AI Protection:</b> Đường dẫn `/internal/ai/**` bị chặn công khai, chỉ chấp nhận header `X-Internal-AI-Key` hợp lệ.</li>
              <li><b style="color:var(--ckat-text);">Version Immutability:</b> Mọi phiên bản đã phát hành bị khóa sửa trực tiếp; cập nhật bắt buộc tạo version mới.</li>
            </ul>
          </div>
        </section>

        <!-- UPCOMING PHASES PLACEHOLDER -->
        <section v-else>
          <div class="ckat-card">
            <h4 class="mb-2">{{ sidebarItems.find(i => i.id === activeSection)?.label }}</h4>
            <p class="m-0" style="color:var(--ckat-muted);">
              Module này thuộc lộ trình <b>{{ sidebarItems.find(i => i.id === activeSection)?.phase }}</b> và sẽ được kích hoạt ở các phase tiếp theo sau khi hoàn tất nghiệm thu Phase 1.
            </p>
          </div>
        </section>
      </main>
    </div>

    <DetectiveAudioSettings :open="audioSettingsOpen" @close="audioSettingsOpen = false" />
  </div>
</template>
