/** Base URL is empty in dev (Vite proxies /api) and set via VITE_API_BASE_URL in production builds. */
export const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? ''

export async function apiGet<T>(path: string): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, { credentials: 'include' })
  if (!res.ok) throw new Error(`Request failed: ${res.status}`)
  return res.json() as Promise<T>
}

export interface Health {
  status: string
  version: string
  time: string
}
