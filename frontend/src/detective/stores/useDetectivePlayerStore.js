import { defineStore } from 'pinia'
import { ref } from 'vue'
import { detectiveRequest } from '../detectiveApi.js'

function getOrCreatePlayerKey() {
  try {
    let key = localStorage.getItem('musicTournamentVoterKey') || localStorage.getItem('ckatPlayerKey')
    if (!key) {
      key = 'det_' + Math.random().toString(36).slice(2, 10)
      localStorage.setItem('ckatPlayerKey', key)
    }
    return key
  } catch {
    return 'det_' + Math.random().toString(36).slice(2, 10)
  }
}

function getStoredName() {
  try {
    return localStorage.getItem('musicTournamentDisplayName') || 'Thám Tử'
  } catch {
    return 'Thám Tử'
  }
}

export const useDetectivePlayerStore = defineStore('detectivePlayer', () => {
  const playerKey = ref(getOrCreatePlayerKey())
  const displayName = ref(getStoredName())
  const publishedCases = ref([])
  const activeRoom = ref(null)
  const loading = ref(false)
  const error = ref('')

  function setDisplayName(name) {
    const clean = (name || '').trim()
    if (!clean) return
    displayName.value = clean
    try {
      localStorage.setItem('musicTournamentDisplayName', clean)
    } catch {}
  }

  async function fetchPublishedCases() {
    loading.value = true
    error.value = ''
    try {
      publishedCases.value = await detectiveRequest('/cases', { token: '' })
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }

  async function createRoom(caseId, roomName = '') {
    error.value = ''
    activeRoom.value = await detectiveRequest('/rooms', {
      method: 'POST',
      token: '',
      body: JSON.stringify({
        caseId,
        playerKey: playerKey.value,
        displayName: displayName.value,
        roomName
      })
    })
    return activeRoom.value
  }

  async function joinRoom(roomCode) {
    error.value = ''
    activeRoom.value = await detectiveRequest(`/rooms/${encodeURIComponent(roomCode.trim())}/join`, {
      method: 'POST',
      token: '',
      body: JSON.stringify({
        playerKey: playerKey.value,
        displayName: displayName.value
      })
    })
    return activeRoom.value
  }

  async function refreshRoom() {
    if (!activeRoom.value?.roomCode) return
    activeRoom.value = await detectiveRequest(
      `/rooms/${encodeURIComponent(activeRoom.value.roomCode)}?playerKey=${encodeURIComponent(playerKey.value)}`,
      { token: '' }
    )
  }

  async function advanceChapter() {
    if (!activeRoom.value?.roomCode) return
    activeRoom.value = await detectiveRequest(
      `/rooms/${encodeURIComponent(activeRoom.value.roomCode)}/advance-chapter?playerKey=${encodeURIComponent(playerKey.value)}`,
      { method: 'POST', token: '' }
    )
  }

  async function addHighlight(payload) {
    await detectiveRequest('/highlights', {
      method: 'POST',
      token: '',
      body: JSON.stringify({
        ...payload,
        roomId: activeRoom.value.roomId,
        playerKey: playerKey.value,
        displayName: displayName.value
      })
    })
    await refreshRoom()
  }

  async function addTeamNote(payload) {
    await detectiveRequest('/team-notes', {
      method: 'POST',
      token: '',
      body: JSON.stringify({
        ...payload,
        roomId: activeRoom.value.roomId,
        playerKey: playerKey.value,
        displayName: displayName.value
      })
    })
    await refreshRoom()
  }

  async function submitTeamDecision(payload) {
    await detectiveRequest('/team-decisions', {
      method: 'POST',
      token: '',
      body: JSON.stringify({
        ...payload,
        roomId: activeRoom.value.roomId,
        playerKey: playerKey.value,
        displayName: displayName.value
      })
    })
    await refreshRoom()
  }

  async function submitConfrontation(payload) {
    const res = await detectiveRequest('/confrontations/submit', {
      method: 'POST',
      token: '',
      body: JSON.stringify({
        ...payload,
        roomId: activeRoom.value.roomId,
        playerKey: playerKey.value,
        displayName: displayName.value
      })
    })
    await refreshRoom()
    return res
  }

  function leaveRoom() {
    activeRoom.value = null
  }

  return {
    playerKey,
    displayName,
    publishedCases,
    activeRoom,
    loading,
    error,
    setDisplayName,
    fetchPublishedCases,
    createRoom,
    joinRoom,
    refreshRoom,
    advanceChapter,
    addHighlight,
    addTeamNote,
    submitTeamDecision,
    submitConfrontation,
    leaveRoom
  }
})
