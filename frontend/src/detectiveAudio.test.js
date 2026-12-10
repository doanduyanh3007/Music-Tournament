import test from 'node:test'
import assert from 'node:assert/strict'
import {
  AUDIO_ZONES,
  BGM_PROFILES,
  AMBIENT_LAYERS,
  SFX_CATALOG,
  resolveCaseAudioProfile,
  listAudioAttributions
} from './detective/audio/audioManifest.js'
import { detectiveAudio } from './detective/audio/AudioManager.js'

test('audio manifest contains source and license metadata for all BGM, ambient and SFX entries', () => {
  const attrs = listAudioAttributions()
  assert.ok(attrs.length >= Object.keys(BGM_PROFILES).length + Object.keys(AMBIENT_LAYERS).length + Object.keys(SFX_CATALOG).length)
  for (const row of attrs) {
    assert.ok(row.source && row.source.length > 0, `Missing source for ${row.id}`)
    assert.ok(row.license && row.license.length > 0, `Missing license for ${row.id}`)
  }
})

test('resolveCaseAudioProfile resolves per-case rain/wind soundscape cleanly without hardcoding globally', () => {
  const sa = resolveCaseAudioProfile({ caseCode: 'CKAT-SA-01', title: 'Bản Án Ba Đêm Mưa' })
  assert.deepEqual(sa.layers, ['rain', 'wind', 'ac', 'crime_scene'])

  const vn = resolveCaseAudioProfile({ caseCode: 'CKAT-VN-01', title: 'Hương Khói Đêm Giỗ Tổ Họ Vũ' })
  assert.deepEqual(vn.layers, ['wind', 'clock', 'office', 'crime_scene'])

  const custom = resolveCaseAudioProfile({
    caseCode: 'CUSTOM-99',
    audioProfile: { label: 'Sân thượng lộng gió', layers: ['wind', 'clock', 'invalid_layer'] }
  })
  assert.deepEqual(custom.layers, ['wind', 'clock'])

  const clockRoom = resolveCaseAudioProfile({
    caseCode: 'DINNER-01',
    title: 'Mâm Cơm Giỗ',
    publicDescription: 'Đồng hồ treo tường điểm 21:17 trong nhà.'
  })
  assert.ok(clockRoom.layers.includes('clock'))
})

test('detectiveAudio operates safely in non-browser environments and respects mute/zone transitions', () => {
  detectiveAudio.loadSettingsForPlayer('test_player_a')
  detectiveAudio.updateSetting({ masterVolume: 0.6, bgmVolume: 0.3, muted: false })
  assert.equal(detectiveAudio.settings.value.masterVolume, 0.6)
  assert.equal(detectiveAudio.settings.value.bgmVolume, 0.3)

  detectiveAudio.toggleMute()
  assert.equal(detectiveAudio.settings.value.muted, true)

  detectiveAudio.setZone(AUDIO_ZONES.BRIEFING, { caseCode: 'CKAT-SA-01' })
  assert.equal(detectiveAudio.currentZone.value, AUDIO_ZONES.BRIEFING)
  assert.deepEqual(detectiveAudio.activeAmbientLayers.value, ['rain', 'wind', 'ac', 'crime_scene'])

  detectiveAudio.playSfx('folder_unseal')
  detectiveAudio.playSfx('verdict_reveal')

  detectiveAudio.stopAllBackground()
  assert.deepEqual(detectiveAudio.activeAmbientLayers.value, [])
})
