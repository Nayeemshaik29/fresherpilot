import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { JobCard as Job, JobFeed } from '@/lib/api'
import { setToken } from '@/lib/auth'
import { timeAgo } from '@/lib/jobs'
import { JobsPage } from '@/pages/JobsPage'
import { JobCard } from './JobCard'
import { JobsNav } from './JobsNav'

const job = (over: Partial<Job> = {}): Job => ({
  id: 1,
  title: 'Junior Java Developer',
  company: 'Acme',
  location: 'Hyderabad, India',
  remote: false,
  applyUrl: 'https://acme.test/jobs/1',
  source: 'greenhouse',
  sourceLabel: 'Company careers page',
  salary: null,
  postedAt: null,
  fresherFriendly: true,
  score: 82,
  matchedSkills: ['Java', 'SQL'],
  missingSkills: ['Docker'],
  reason: 'Uses Java, SQL · Fresher-friendly',
  status: 'NEW',
  ...over,
})

function wrap(ui: React.ReactNode) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

afterEach(() => {
  setToken(null)
  vi.unstubAllGlobals()
})

describe('JobCard', () => {
  it('shows match, skills you have vs to learn, and a safe external apply link', () => {
    wrap(<JobCard job={job()} />)
    expect(screen.getByRole('img', { name: '82% match' })).toBeInTheDocument()
    expect(within(screen.getByRole('list', { name: 'You have' })).getAllByRole('listitem').map((l) => l.textContent)).toEqual(['Java', 'SQL'])
    expect(within(screen.getByRole('list', { name: 'Skills to learn' })).getByText('Docker')).toBeInTheDocument()
    const apply = screen.getByRole('link', { name: /Apply/ })
    expect(apply).toHaveAttribute('href', 'https://acme.test/jobs/1')
    expect(apply).toHaveAttribute('target', '_blank')
    expect(apply).toHaveAttribute('rel', 'noopener noreferrer')
    expect(screen.getByRole('button', { name: 'Save job' })).toHaveAttribute('aria-pressed', 'false')
  })

  it('saving refreshes the application board, which now has a card for the job', async () => {
    setToken('a.b.c')
    const fetchSpy = vi.fn(async (url: string) => ({ ok: true, status: 200, json: async () => (url === '/api/applications' ? [] : job({ status: 'SAVED' })) }))
    vi.stubGlobal('fetch', fetchSpy)
    wrap(<><JobsNav /><JobCard job={job()} /></>)
    const boardLoads = () => fetchSpy.mock.calls.filter(([u]) => u === '/api/applications').length
    await waitFor(() => expect(boardLoads()).toBe(1))
    fireEvent.click(screen.getByRole('button', { name: 'Save job' }))
    await waitFor(() => expect(boardLoads()).toBe(2))
  })

  it('saving calls the status API', async () => {
    const fetchSpy = vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => job({ status: 'SAVED' }) })
    vi.stubGlobal('fetch', fetchSpy)
    wrap(<JobCard job={job()} />)
    fireEvent.click(screen.getByRole('button', { name: 'Save job' }))
    await waitFor(() => expect(fetchSpy).toHaveBeenCalled())
    const [url, init] = fetchSpy.mock.calls[0]
    expect(url).toBe('/api/jobs/1/status')
    expect(init.method).toBe('PUT')
    expect(JSON.parse(init.body)).toEqual({ status: 'SAVED' })
  })
})

/** Job feed for /api/jobs/feed, empty list for the tracker count in the Jobs header. */
function feedOnly(body: unknown) {
  return vi.fn(async (url: string) => ({ ok: true, status: 200, json: async () => (url === '/api/applications' ? [] : body) }))
}

describe('JobsPage', () => {
  const feed = (over: Partial<JobFeed>): JobFeed => ({ state: 'READY', items: [], hasMore: false, matchedAt: null, ...over })

  it('asks to finish the profile when there is none', async () => {
    setToken('a.b.c')
    vi.stubGlobal('fetch', feedOnly(feed({ state: 'NO_PROFILE' })))
    wrap(<JobsPage />)
    expect(await screen.findByText(/Save your profile first/)).toBeInTheDocument()
  })

  it('lists jobs and switches filters', async () => {
    setToken('a.b.c')
    const fetchSpy = vi.fn().mockImplementation(async (url: string) => ({
      ok: true,
      status: 200,
      json: async () => (url === '/api/applications' ? [] : url.includes('filter=saved') ? feed({}) : feed({ items: [job(), job({ id: 2, title: 'Frontend Intern', remote: true })] })),
    }))
    vi.stubGlobal('fetch', fetchSpy)
    wrap(<JobsPage />)
    expect(await screen.findByRole('heading', { name: 'Junior Java Developer' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Frontend Intern' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('tab', { name: 'Saved' }))
    expect(await screen.findByText(/haven't saved any jobs/)).toBeInTheDocument()
    expect(fetchSpy.mock.calls.some(([u]) => String(u).includes('filter=saved'))).toBe(true)
  })

  it('shows a progress note while matching', async () => {
    setToken('a.b.c')
    vi.stubGlobal('fetch', feedOnly(feed({ state: 'MATCHING' })))
    wrap(<JobsPage />)
    expect(await screen.findByText(/Finding jobs that match/)).toBeInTheDocument()
  })
})

describe('timeAgo', () => {
  it('formats relative time', () => {
    const now = Date.parse('2026-11-30T12:00:00Z')
    expect(timeAgo('2026-11-27T12:00:00Z', 'en', now)).toBe('3 days ago')
    expect(timeAgo('2026-11-30T09:00:00Z', 'en', now)).toBe('3 hours ago')
    expect(timeAgo(null)).toBeNull()
  })
})
