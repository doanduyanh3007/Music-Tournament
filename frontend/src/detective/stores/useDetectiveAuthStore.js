import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { detectiveRequest, getStoredDetectiveToken, setStoredDetectiveToken } from '../detectiveApi.js'

export const useDetectiveAuthStore = defineStore('detectiveAuth', () => {
  const token = ref(getStoredDetectiveToken())
  const user = ref(null)
  const loading = ref(false)
  const error = ref('')

  const isAuthenticated = computed(() => Boolean(token.value && user.value))
  const isStudioMember = computed(() =>
    user.value?.role === 'ADMIN' || user.value?.role === 'REVIEWER'
  )
  const isAdmin = computed(() => user.value?.role === 'ADMIN')

  async function restoreSession() {
    if (!token.value) {
      user.value = null
      return false
    }
    loading.value = true
    error.value = ''
    try {
      user.value = await detectiveRequest('/auth/me', { token: token.value })
      return true
    } catch {
      logout()
      return false
    } finally {
      loading.value = false
    }
  }

  async function login(identifier, password) {
    loading.value = true
    error.value = ''
    try {
      const data = await detectiveRequest('/auth/login', {
        method: 'POST',
        token: '',
        body: JSON.stringify({ identifier, password })
      })
      token.value = data.token
      setStoredDetectiveToken(data.token)
      user.value = {
        username: data.username,
        email: data.email,
        displayName: data.displayName,
        role: data.role
      }
      return data
    } catch (e) {
      error.value = e.message || 'Đăng nhập thất bại.'
      throw e
    } finally {
      loading.value = false
    }
  }

  function logout() {
    token.value = ''
    user.value = null
    setStoredDetectiveToken('')
  }

  return {
    token,
    user,
    loading,
    error,
    isAuthenticated,
    isStudioMember,
    isAdmin,
    restoreSession,
    login,
    logout
  }
})
