<script setup>
import { computed, ref } from 'vue'
import { useDetectiveAudio } from './AudioManager.js'
import { AMBIENT_LAYERS, BGM_PROFILES, listAudioAttributions } from './audioManifest.js'

const props = defineProps({
  open: { type: Boolean, default: false }
})

const emit = defineEmits(['close'])

const audio = useDetectiveAudio()
const showAttributions = ref(false)
const attributions = computed(() => listAudioAttributions())

const activeZoneLabel = computed(() => {
  return BGM_PROFILES[audio.currentZone.value]?.title || 'Tạm dừng (Ngoài màn điều tra)'
})

const activeAmbientLabel = computed(() => {
  if (!audio.activeAmbientLayers.value.length) return 'Không bật âm thanh môi trường'
  return audio.activeAmbientLayers.value.map(k => AMBIENT_LAYERS[k]?.label || k).join(' · ')
})

function pct(v) {
  return Math.round((v || 0) * 100)
}
</script>

<template>
  <div v-if="open" class="ckat-modal-backdrop" style="z-index: 1080;" @click.self="emit('close')">
    <div class="ckat-modal-card" style="max-width: 560px;">
      <div class="d-flex justify-content-between align-items-start mb-3">
        <div>
          <span class="ckat-badge crimson me-2">AUDIO ENGINE</span>
          <h4 class="mt-2 mb-0">Cài Đặt Âm Thanh CkaT Detective</h4>
          <small style="color: var(--ckat-muted);">Lưu tự động theo hồ sơ người chơi · Có hiệu lực tức thì</small>
        </div>
        <button class="ckat-btn" @click="audio.playSfx('modal_close'); emit('close')">✕ Đóng</button>
      </div>

      <div class="ckat-card mb-3 d-flex justify-content-between align-items-center flex-wrap gap-2">
        <div>
          <div style="font-size: 12px; color: var(--ckat-muted);">Trạng thái hệ thống</div>
          <div style="font-weight: 700; font-size: 13px;">
            {{ audio.settings.value.muted ? '🔇 Đang tắt toàn bộ âm thanh' : '🔊 Đang bật — ' + activeZoneLabel }}
          </div>
          <div style="font-size: 11px; color: var(--ckat-muted); margin-top: 2px;">
            Môi trường: {{ activeAmbientLabel }}
          </div>
        </div>
        <button
          class="ckat-btn"
          :class="{ 'ckat-btn-crimson': !audio.settings.value.muted }"
          @click="audio.toggleMute()"
        >
          {{ audio.settings.value.muted ? 'Bật lại âm thanh' : '🔇 Tắt toàn bộ' }}
        </button>
      </div>

      <div class="ckat-card d-flex flex-column gap-3 mb-3">
        <div>
          <div class="d-flex justify-content-between mb-1" style="font-size: 13px;">
            <b>Âm lượng tổng</b>
            <code>{{ pct(audio.settings.value.masterVolume) }}%</code>
          </div>
          <input
            type="range"
            min="0"
            max="1"
            step="0.02"
            class="w-100"
            style="accent-color: #dc2626;"
            :value="audio.settings.value.masterVolume"
            @input="audio.updateSetting({ masterVolume: parseFloat($event.target.value), muted: false })"
          >
        </div>

        <div>
          <div class="d-flex justify-content-between mb-1" style="font-size: 13px;">
            <span>Nhạc nền trinh thám (BGM)</span>
            <code>{{ pct(audio.settings.value.bgmVolume) }}%</code>
          </div>
          <input
            type="range"
            min="0"
            max="1"
            step="0.02"
            class="w-100"
            style="accent-color: #dc2626;"
            :value="audio.settings.value.bgmVolume"
            @input="audio.updateSetting({ bgmVolume: parseFloat($event.target.value) })"
          >
        </div>

        <div>
          <div class="d-flex justify-content-between mb-1" style="font-size: 13px;">
            <span>Âm thanh môi trường theo vụ án</span>
            <code>{{ pct(audio.settings.value.ambientVolume) }}%</code>
          </div>
          <input
            type="range"
            min="0"
            max="1"
            step="0.02"
            class="w-100"
            style="accent-color: #dc2626;"
            :value="audio.settings.value.ambientVolume"
            @input="audio.updateSetting({ ambientVolume: parseFloat($event.target.value) })"
          >
        </div>

        <div>
          <div class="d-flex justify-content-between mb-1" style="font-size: 13px;">
            <span>Hiệu ứng giao diện, điều tra &amp; thông báo</span>
            <code>{{ pct(audio.settings.value.sfxVolume) }}%</code>
          </div>
          <input
            type="range"
            min="0"
            max="1"
            step="0.02"
            class="w-100"
            style="accent-color: #dc2626;"
            :value="audio.settings.value.sfxVolume"
            @input="audio.updateSetting({ sfxVolume: parseFloat($event.target.value) })"
          >
        </div>
      </div>

      <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-2">
        <button class="ckat-btn" @click="audio.unlock(); audio.playSfx('clue_reveal')">
          ▶ Thử âm thanh hiệu ứng
        </button>
        <button class="ckat-btn" @click="showAttributions = !showAttributions">
          {{ showAttributions ? '▲ Ẩn nguồn & giấy phép' : 'ℹ Nguồn & Giấy phép tài nguyên (' + attributions.length + ')' }}
        </button>
      </div>

      <div v-if="showAttributions" class="ckat-card mt-2" style="max-height: 210px; overflow-y: auto; font-size: 11px;">
        <div
          v-for="item in attributions"
          :key="item.id"
          class="py-1 d-flex justify-content-between gap-2"
          style="border-bottom: 1px solid var(--ckat-border);"
        >
          <span><b>{{ item.label }}</b> <span style="color: var(--ckat-muted);">({{ item.group }})</span></span>
          <span style="color: #93c5fd; text-align: right;">{{ item.license }}</span>
        </div>
      </div>
    </div>
  </div>
</template>
