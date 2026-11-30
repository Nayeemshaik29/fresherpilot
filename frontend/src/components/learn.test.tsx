import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '@/lib/auth'
import { loadRoadmaps } from '@/lib/content'
import type { Progress, SkillGapReport } from '@/lib/learn'
import { LearnPage } from '@/pages/LearnPage'
import { RoadmapPage } from '@/pages/RoadmapPage'

afterEach(() => {
  setToken(null)
  vi.unstubAllGlobals()
})

const progress = (over: Partial<Progress> = {}): Progress => ({
  streak: { current: 0, longest: 0, activeToday: false },
  roadmaps: [],
  today: null,
  ...over,
})

const gaps: SkillGapReport = {
  state: 'READY',
  matchedJobs: 20,
  gaps: [
    { skill: 'Docker', jobs: 12, percent: 60, learn: { roadmapId: 'cloud-basics', resources: [] } },
    { skill: 'Kafka', jobs: 5, percent: 25, learn: { roadmapId: null, resources: [{ title: 'Apache Kafka quickstart', url: 'https://kafka.apache.org/quickstart/', type: 'docs' }] } },
  ],
  strengths: [],
}

function mockApi(routes: Record<string, unknown>) {
  const spy = vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`
    const body = routes[key] ?? routes[url]
    if (body === undefined) return { ok: false, status: 404, json: async () => ({ code: 'not_found' }) }
    return { ok: true, status: 200, json: async () => body }
  })
  vi.stubGlobal('fetch', spy)
  return spy
}

function renderAt(path: string) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/learn" element={<LearnPage />} />
          <Route path="/learn/:id" element={<RoadmapPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('content', () => {
  it('loads all bundled roadmaps with unique ids and https resources', async () => {
    const all = await loadRoadmaps()
    expect(all.length).toBeGreaterThanOrEqual(10)
    expect(new Set(all.map((r) => r.id)).size).toBe(all.length)
    for (const r of all) for (const s of r.steps) for (const res of s.resources) expect(res.url).toMatch(/^https:\/\//)
  })
})

describe('LearnPage', () => {
  it('shows skill gaps with a roadmap or a direct free link, and recommends matching roadmaps', async () => {
    setToken('a.b.c')
    const spy = mockApi({ '/api/learn/progress': progress(), '/api/skills/gaps': gaps, 'POST /api/profile/skills': { profile: {}, status: 'CONFIRMED' } })
    renderAt('/learn')
    expect(await screen.findByText('Based on your 20 matched jobs.')).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Docker: wanted by 60% of your matched jobs' })).toHaveAttribute('aria-valuenow', '60')
    expect(await screen.findByRole('link', { name: 'Learn: Cloud & DevOps basics' })).toHaveAttribute('href', '/learn/cloud-basics')
    expect(screen.getByRole('link', { name: /Apache Kafka quickstart/ })).toHaveAttribute('href', 'https://kafka.apache.org/quickstart/')
    const cloudCard = (await screen.findAllByRole('link', { name: /Cloud & DevOps basics/ })).find((a) => a.getAttribute('href') === '/learn/cloud-basics' && a.textContent?.includes('For you'))
    expect(cloudCard).toBeDefined()

    fireEvent.click(screen.getAllByRole('button', { name: 'I know this' })[0])
    await waitFor(() => expect(spy.mock.calls.some(([u, i]) => u === '/api/profile/skills' && JSON.parse(String(i?.body)).skill === 'Docker')).toBe(true))
  })

  it('signed-out users can still browse roadmaps', async () => {
    mockApi({})
    renderAt('/learn')
    expect(await screen.findByText(/Sign in to track progress/)).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: /Data Structures & Algorithms/ })).toBeInTheDocument()
  })
})

describe('RoadmapPage', () => {
  it('starts a roadmap and marks a step done', async () => {
    setToken('a.b.c')
    const started = progress({ roadmaps: [{ roadmapId: 'git', startedAt: '2026-11-30T00:00:00Z', completedSteps: [], totalSteps: 4, done: false }], today: { roadmapId: 'git', stepId: 'basics' } })
    const afterStep = progress({
      streak: { current: 1, longest: 1, activeToday: true },
      roadmaps: [{ roadmapId: 'git', startedAt: '2026-11-30T00:00:00Z', completedSteps: ['basics'], totalSteps: 4, done: false }],
      today: { roadmapId: 'git', stepId: 'github-flow' },
    })
    const spy = mockApi({
      'GET /api/learn/progress': progress(),
      'POST /api/learn/roadmaps/git/start': started,
      'PUT /api/learn/roadmaps/git/steps/basics': afterStep,
    })
    renderAt('/learn/git')
    fireEvent.click(await screen.findByRole('button', { name: 'Start this roadmap' }))
    const step = await screen.findByRole('checkbox', { name: 'Mark "Commit, branch, merge" as done' })
    fireEvent.click(step)
    await waitFor(() => expect(step).toHaveAttribute('aria-checked', 'true'))
    expect(screen.getByLabelText('1-day learning streak')).toBeInTheDocument()
    expect(spy.mock.calls.some(([u, i]) => u === '/api/learn/roadmaps/git/steps/basics' && i?.method === 'PUT')).toBe(true)
    const resources = screen.getByRole('list', { name: 'Free resources for Commit, branch, merge' })
    for (const a of within(resources).getAllByRole('link')) expect(a).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('handles unknown roadmap ids', async () => {
    mockApi({})
    renderAt('/learn/nope')
    expect(await screen.findByText("This roadmap doesn't exist.")).toBeInTheDocument()
  })
})
