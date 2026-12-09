const TOKEN_STORAGE_KEY = 'ckatDetectiveToken'

export function getStoredDetectiveToken() {
  try {
    return localStorage.getItem(TOKEN_STORAGE_KEY) || ''
  } catch {
    return ''
  }
}

export function setStoredDetectiveToken(token) {
  try {
    if (token) localStorage.setItem(TOKEN_STORAGE_KEY, token)
    else localStorage.removeItem(TOKEN_STORAGE_KEY)
  } catch {}
}

export async function detectiveRequest(path, options = {}) {
  const token = options.token !== undefined ? options.token : getStoredDetectiveToken()
  const headers = {
    'Content-Type': 'application/json',
    ...(options.headers || {})
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  const res = await fetch(`/api/detective${path}`, {
    ...options,
    headers
  })

  const text = await res.text()
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = { message: text }
    }
  }

  if (!res.ok) {
    const err = new Error(data?.message || `Yêu cầu thất bại (${res.status})`)
    err.status = res.status
    err.payload = data
    throw err
  }
  return data
}
