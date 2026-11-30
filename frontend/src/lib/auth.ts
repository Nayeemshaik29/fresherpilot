import { useSyncExternalStore } from 'react'

/**
 * Access token store. localStorage so the installed PWA stays signed in; falls back to memory when storage is
 * blocked (private mode). Cross-site cookies are unreliable on iOS Safari, so the API uses bearer tokens.
 */
const KEY = 'fp-token'
let memoryToken: string | null = null
const listeners = new Set<() => void>()

function read(): string | null {
  try {
    return localStorage.getItem(KEY) ?? memoryToken
  } catch {
    return memoryToken
  }
}

export function getToken(): string | null {
  return read()
}

export function setToken(token: string | null) {
  memoryToken = token
  try {
    if (token) localStorage.setItem(KEY, token)
    else localStorage.removeItem(KEY)
  } catch {
    /* storage blocked: memory only */
  }
  listeners.forEach((l) => l())
}

export function useToken(): string | null {
  return useSyncExternalStore(
    (l) => {
      listeners.add(l)
      return () => listeners.delete(l)
    },
    read,
    () => null,
  )
}

/** The backend redirects to /auth/callback#token=… after Google sign-in. */
export function tokenFromFragment(hash: string): string | null {
  const params = new URLSearchParams(hash.startsWith('#') ? hash.slice(1) : hash)
  const token = params.get('token')
  return token && /^[\w-]+\.[\w-]+\.[\w-]+$/.test(token) ? token : null
}
