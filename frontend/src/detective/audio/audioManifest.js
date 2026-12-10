/**
 * Resource manifest, procedural profiles, per-case ambient definitions,
 * and source/license attribution registry for CkaT Detective Audio System.
 */

export const AUDIO_ZONES = {
  IDLE: 'idle',
  HOME: 'home',
  LOBBY: 'lobby',
  BRIEFING: 'briefing',
  READING: 'reading',
  INVESTIGATION: 'investigation',
  CONFRONTATION: 'confrontation',
  ENDING: 'ending'
}

export const BGM_PROFILES = {
  [AUDIO_ZONES.HOME]: {
    id: 'bgm-home',
    title: 'Hồ Sơ Đêm Trực (Trang chủ)',
    tempoMs: 1250,
    rootHz: 220.0, // A3 minor atmospheric
    scaleIntervals: [0, 3, 7, 10, 12],
    waveform: 'sine',
    brightnessHz: 780,
    gainTrim: 0.22,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  },
  [AUDIO_ZONES.LOBBY]: {
    id: 'bgm-lobby',
    title: 'Tổ Điều Tra Chờ Lệnh (Phòng chờ)',
    tempoMs: 1120,
    rootHz: 196.0, // G3 moody
    scaleIntervals: [0, 3, 7, 10, 14],
    waveform: 'triangle',
    brightnessHz: 680,
    gainTrim: 0.20,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  },
  [AUDIO_ZONES.BRIEFING]: {
    id: 'bgm-briefing',
    title: 'Đường Dây Nóng Đêm Khuya (Tiếp nhận vụ án)',
    tempoMs: 1400,
    rootHz: 164.81, // E3 low suspense
    scaleIntervals: [0, 2, 3, 7, 10],
    waveform: 'sine',
    brightnessHz: 540,
    gainTrim: 0.24,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  },
  [AUDIO_ZONES.READING]: {
    id: 'bgm-reading',
    title: 'Đọc Biên Bản Tĩnh Lặng (Đọc tài liệu)',
    tempoMs: 1650,
    rootHz: 174.61, // F3 soft focus
    scaleIntervals: [0, 4, 7, 11],
    waveform: 'sine',
    brightnessHz: 420,
    gainTrim: 0.14,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  },
  [AUDIO_ZONES.INVESTIGATION]: {
    id: 'bgm-investigation',
    title: 'Sợi Chỉ Đỏ Trên Bảng Ghim (Điều tra)',
    tempoMs: 980,
    rootHz: 185.0, // F#3 analytical pulse
    scaleIntervals: [0, 3, 7, 11, 14],
    waveform: 'triangle',
    brightnessHz: 620,
    gainTrim: 0.21,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  },
  [AUDIO_ZONES.CONFRONTATION]: {
    id: 'bgm-confrontation',
    title: 'Phòng Thẩm Vấn Áp Lực (Đối chất)',
    tempoMs: 760,
    rootHz: 146.83, // D3 tense bassline + minor 2nd tension
    scaleIntervals: [0, 1, 5, 7, 10],
    waveform: 'triangle',
    brightnessHz: 720,
    gainTrim: 0.24,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  },
  [AUDIO_ZONES.ENDING]: {
    id: 'bgm-ending',
    title: 'Hồ Sơ Khép Lại (Kết thúc vụ án)',
    tempoMs: 1450,
    rootHz: 220.0,
    scaleIntervals: [0, 4, 7, 9, 12],
    waveform: 'sine',
    brightnessHz: 860,
    gainTrim: 0.22,
    optionalUrl: '',
    source: 'CkaT Detective Original Procedural Synth (Web Audio API)',
    license: 'Internal Project Asset — CC0 / Original'
  }
}

export const AMBIENT_LAYERS = {
  rain: {
    id: 'amb-rain',
    label: 'Tiếng mưa đêm ngoài cửa sổ',
    generator: 'rain',
    gainTrim: 0.16,
    optionalUrl: '',
    source: 'CkaT Procedural Pink-Noise Rain Filter',
    license: 'Internal Project Asset — CC0 / Original'
  },
  wind: {
    id: 'amb-wind',
    label: 'Tiếng gió rít khe cửa',
    generator: 'wind',
    gainTrim: 0.12,
    optionalUrl: '',
    source: 'CkaT Procedural Bandpass Wind Sweep',
    license: 'Internal Project Asset — CC0 / Original'
  },
  clock: {
    id: 'amb-clock',
    label: 'Tiếng đồng hồ treo tường tích tắc',
    generator: 'clock',
    gainTrim: 0.14,
    optionalUrl: '',
    source: 'CkaT Procedural Mechanical Escapement Tick',
    license: 'Internal Project Asset — CC0 / Original'
  },
  ac: {
    id: 'amb-ac',
    label: 'Tiếng điều hòa phòng trực',
    generator: 'ac',
    gainTrim: 0.08,
    optionalUrl: '',
    source: 'CkaT Procedural Low-Frequency Air Hum',
    license: 'Internal Project Asset — CC0 / Original'
  },
  office: {
    id: 'amb-office',
    label: 'Không khí phòng làm việc trực ban đêm',
    generator: 'office',
    gainTrim: 0.10,
    optionalUrl: '',
    source: 'CkaT Procedural Warm Room-Tone Floor',
    license: 'Internal Project Asset — CC0 / Original'
  },
  crime_scene: {
    id: 'amb-scene',
    label: 'Hiện trường khu tập thể tĩnh mịch',
    generator: 'crime_scene',
    gainTrim: 0.12,
    optionalUrl: '',
    source: 'CkaT Procedural Hollow Corridor Reverb Bed',
    license: 'Internal Project Asset — CC0 / Original'
  }
}

/**
 * Per-case environmental soundscape presets.
 * A case may declare its own explicit `audioProfile` object on `summary`,
 * or match a known case code / descriptive setting keywords dynamically.
 */
export const CASE_AUDIO_PROFILES = {
  'CKAT-SA-01': {
    label: 'Khu tập thể Thanh Hà — Đêm mưa to',
    layers: ['rain', 'wind', 'ac', 'crime_scene']
  },
  'CKAT-VN-01': {
    label: 'Từ đường họ Vũ, Làng mộc Đông Ngàn — Đêm trước Giỗ Tổ',
    layers: ['wind', 'clock', 'office', 'crime_scene']
  }
}

export function resolveCaseAudioProfile(caseSummary) {
  if (!caseSummary) {
    return { label: 'Phòng trực ban Đội Điều Tra', layers: ['office', 'clock', 'ac'] }
  }
  if (caseSummary.audioProfile && Array.isArray(caseSummary.audioProfile.layers)) {
    return {
      label: caseSummary.audioProfile.label || caseSummary.title || 'Bối cảnh vụ án',
      layers: caseSummary.audioProfile.layers.filter(l => Boolean(AMBIENT_LAYERS[l]))
    }
  }
  if (caseSummary.caseCode && CASE_AUDIO_PROFILES[caseSummary.caseCode]) {
    return CASE_AUDIO_PROFILES[caseSummary.caseCode]
  }
  const text = `${caseSummary.title || ''} ${caseSummary.publicDescription || ''}`.toLowerCase()
  const layers = ['office']
  if (/(mưa|bão|ẩm|đêm lạnh|ngõ|tập thể)/.test(text)) layers.push('rain')
  if (/(gió|sân thượng|hành lang|ven sông|đồi)/.test(text)) layers.push('wind')
  if (/(đồng hồ|giờ|21:17|ca trực|tối qua|nhà)/.test(text)) layers.push('clock')
  if (/(văn phòng|phòng khám|công ty|camera|bệnh viện)/.test(text)) layers.push('ac')
  if (layers.length === 1) layers.push('clock', 'ac')
  return {
    label: caseSummary.title || 'Bối cảnh hiện trường',
    layers: Array.from(new Set(layers)).slice(0, 4)
  }
}

export const SFX_CATALOG = {
  // 2.3 UI SFX
  ui_click: { category: 'ui', label: 'Nhấn nút điều khiển', source: 'Procedural Synth', license: 'CC0 / Original' },
  modal_open: { category: 'ui', label: 'Mở cửa sổ / ngăn kéo', source: 'Procedural Synth', license: 'CC0 / Original' },
  modal_close: { category: 'ui', label: 'Đóng cửa sổ', source: 'Procedural Synth', license: 'CC0 / Original' },
  page_turn: { category: 'ui', label: 'Chuyển trang tài liệu', source: 'Procedural Synth', license: 'CC0 / Original' },
  doc_open: { category: 'ui', label: 'Mở biên bản giấy', source: 'Procedural Synth', license: 'CC0 / Original' },
  doc_close: { category: 'ui', label: 'Gấp biên bản giấy', source: 'Procedural Synth', license: 'CC0 / Original' },
  tab_switch: { category: 'ui', label: 'Chuyển tab khu vực', source: 'Procedural Synth', license: 'CC0 / Original' },
  note_save: { category: 'ui', label: 'Lưu ghi chú', source: 'Procedural Synth', license: 'CC0 / Original' },
  dialog_confirm: { category: 'ui', label: 'Xác nhận hộp thoại', source: 'Procedural Synth', license: 'CC0 / Original' },

  // 2.4 Investigation SFX
  evidence_pin: { category: 'investigation', label: 'Ghim bằng chứng lên bảng', source: 'Procedural Synth', license: 'CC0 / Original' },
  doc_highlight: { category: 'investigation', label: 'Đánh dấu trích đoạn', source: 'Procedural Synth', license: 'CC0 / Original' },
  note_create: { category: 'investigation', label: 'Tạo ghi chú điều tra', source: 'Procedural Synth', license: 'CC0 / Original' },
  string_link: { category: 'investigation', label: 'Nối sợi chỉ đỏ liên kết', source: 'Procedural Synth', license: 'CC0 / Original' },
  clue_reveal: { category: 'investigation', label: 'Phát hiện manh mối mới', source: 'Procedural Synth', license: 'CC0 / Original' },
  folder_unseal: { category: 'investigation', label: 'Bóc niêm phong hồ sơ', source: 'Procedural Synth', license: 'CC0 / Original' },
  chapter_complete: { category: 'investigation', label: 'Hoàn thành chặng điều tra', source: 'Procedural Synth', license: 'CC0 / Original' },
  submit_conclusion: { category: 'investigation', label: 'Đưa ra kết luận', source: 'Procedural Synth', license: 'CC0 / Original' },

  // 2.5 Notifications & Results SFX
  doc_new: { category: 'notification', label: 'Có tài liệu mới', source: 'Procedural Synth', license: 'CC0 / Original' },
  player_join: { category: 'notification', label: 'Có thành viên tham gia phòng', source: 'Procedural Synth', license: 'CC0 / Original' },
  team_consensus: { category: 'notification', label: 'Đội xác nhận lựa chọn', source: 'Procedural Synth', license: 'CC0 / Original' },
  chapter_unlock: { category: 'notification', label: 'Mở khóa chặng mới', source: 'Procedural Synth', license: 'CC0 / Original' },
  case_complete: { category: 'notification', label: 'Hoàn thành vụ án', source: 'Procedural Synth', license: 'CC0 / Original' },
  verdict_reveal: { category: 'notification', label: 'Nhận kết quả cuối cùng', source: 'Procedural Synth', license: 'CC0 / Original' },
  phone_ring: { category: 'notification', label: 'Tín hiệu cuộc gọi nội bộ', source: 'Procedural Synth', license: 'CC0 / Original' }
}

export function listAudioAttributions() {
  const rows = []
  Object.values(BGM_PROFILES).forEach(b => {
    rows.push({ id: b.id, group: 'Nhạc nền', label: b.title, source: b.source, license: b.license })
  })
  Object.values(AMBIENT_LAYERS).forEach(a => {
    rows.push({ id: a.id, group: 'Âm thanh môi trường', label: a.label, source: a.source, license: a.license })
  })
  Object.entries(SFX_CATALOG).forEach(([key, s]) => {
    rows.push({ id: key, group: `Hiệu ứng (${s.category})`, label: s.label, source: s.source, license: s.license })
  })
  return rows
}
