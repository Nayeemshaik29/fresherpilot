import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, REQUEST_TIMEOUT_MS, api } from './api'

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('api timeout', () => {
  it('gives up on a request that never answers and reports a timeout, not an offline error', async () => {
    vi.useFakeTimers()
    vi.stubGlobal('fetch', (_url: string, init: RequestInit) => new Promise((_, reject) => {
      init.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')))
    }))
    const result = api.get('/api/jobs/feed').catch((e: unknown) => e)
    await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS + 1)
    const err = await result
    expect(err).toBeInstanceOf(ApiError)
    expect((err as ApiError).code).toBe('timeout')
  })

  it('still reports offline when the network fails fast', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')))
    const err = await api.get('/api/me').catch((e: unknown) => e)
    expect((err as ApiError).code).toBe('network')
  })

  it('returns data for a normal answer', async () => {
    vi.stubGlobal('fetch', async () => new Response(JSON.stringify({ ok: true }), { status: 200 }))
    expect(await api.get('/api/health')).toEqual({ ok: true })
  })
})
