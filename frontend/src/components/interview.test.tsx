import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AppRoutes } from '@/App'
import { setToken } from '@/lib/auth'

const q = (position: number, over = {}) => ({ position, kind: 'TECHNICAL', topic: 'Java', question: `Question ${position}?`, tip: null, answer: null as string | null, feedback: null as unknown, ...over })
const base = { id: 5, role: null, company: null, createdAt: new Date().toISOString(), finished: false, review: null }
const feedback = { points: [{ label: 'Keys go into buckets', hit: true }, { label: 'equals() finds the key', hit: false }], words: 6, sample: 'A HashMap keeps an array of buckets.' }
let sent: { url: string; body: unknown }[]

beforeEach(() => {
  setToken('a.b.c')
  sent = []
  sessionStorage.clear()
  localStorage.removeItem('nsb-voice-ok')
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    const body = init?.body ? JSON.parse(String(init.body)) : undefined
    if (init?.method && init.method !== 'GET') sent.push({ url, body })
    const json = url === '/api/me' ? { id: 'u', email: 'a@x.com', name: 'Asha', profileStatus: 'CONFIRMED', consentRequired: false }
      : url === '/api/interviews' && init?.method === 'POST' ? { ...base, questions: [q(0), q(1)] }
        : url === '/api/interviews' ? []
          : url.includes('/answers/') ? q(0, { answer: body.answer, feedback })
            : url.endsWith('/finish') ? { ...base, finished: true, questions: [q(0, { answer: 'x', feedback }), q(1)], review: { answered: 1, covered: 1, total: 2, revise: [{ topic: 'Java', learn: { roadmapId: 'java-spring-boot', resources: [] } }], ai: null } }
              : { ...base, questions: [q(0), q(1)] }
    return { ok: true, status: 200, json: async () => json }
  }))
})
afterEach(() => {
  setToken(null)
  delete (window as unknown as Record<string, unknown>).webkitSpeechRecognition
})

const renderAt = (path: string) => render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><MemoryRouter initialEntries={[path]}><AppRoutes /></MemoryRouter></QueryClientProvider>,
)

describe('mock interview', () => {
  it('starts for a job, checks an answer, and ends with topics to revise', async () => {
    renderAt('/learn/interview?job=42')
    fireEvent.click(await screen.findByRole('button', { name: 'Start interview' }))
    expect(await screen.findByRole('heading', { name: 'Question 0?' })).toBeInTheDocument()
    expect(sent[0]).toEqual({ url: '/api/interviews', body: { jobId: 42 } })
    expect(screen.getByText(/can't turn speech into text/)).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Your answer'), { target: { value: 'Keys go into buckets' } })
    fireEvent.click(screen.getByRole('button', { name: 'Check my answer' }))
    expect(await screen.findByText('You mentioned 1 of 2 key points')).toBeInTheDocument()
    expect(screen.getByText(/can't tell if a statement is correct/)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Next question' }))
    fireEvent.click(screen.getByRole('button', { name: 'Finish and see my review' }))
    expect(await screen.findByRole('link', { name: 'Java' })).toHaveAttribute('href', '/learn/java-spring-boot')
    expect(screen.queryByText("Coach's notes")).toBeNull()
  })

  it('explains where speech goes before listening, then adds phrases to the answer', async () => {
    const made: Record<string, unknown>[] = []
    class Fake { start = vi.fn(); abort = vi.fn(); constructor() { made.push(this as unknown as Record<string, unknown>) } }
    ;(window as unknown as Record<string, unknown>).webkitSpeechRecognition = Fake
    renderAt('/learn/interview/5')
    fireEvent.click(await screen.findByRole('button', { name: 'Speak' }))
    expect(screen.getByText(/sent to the browser's maker/)).toBeInTheDocument()
    expect(made).toHaveLength(0)
    fireEvent.click(screen.getByRole('button', { name: 'Use my voice' }))
    const rec = made[0] as { lang: string; start: ReturnType<typeof vi.fn>; abort: ReturnType<typeof vi.fn>; onresult: (e: unknown) => void; onend: () => void; onerror: (e: unknown) => void }
    expect(rec.lang).toBe('en-IN')
    const say = (text: string) => act(() => rec.onresult({ resultIndex: 0, results: [Object.assign([{ transcript: text }], { isFinal: true })] }))
    say('a hash map')
    act(() => rec.onend()) // pause: keeps listening
    expect(rec.start).toHaveBeenCalledTimes(2)
    say('uses buckets')
    expect(screen.getByLabelText('Your answer')).toHaveValue('a hash map uses buckets')
    act(() => rec.onerror({ error: 'not-allowed' }))
    expect(screen.getByRole('alert')).toHaveTextContent('microphone is blocked')
    await waitFor(() => expect(rec.abort).toHaveBeenCalled())
  })
})
