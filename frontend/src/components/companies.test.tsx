import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AppRoutes } from '@/App'
import { setToken } from '@/lib/auth'

const co = (over: object) => ({ id: 'meesho', name: 'Meesho', careersUrl: 'https://jobs.lever.co/meesho', live: true, openings: 60, newToday: 3, fresher: 5, hasContacts: true, ...over })
const wipro = co({ id: 'wipro', name: 'Wipro', live: false, openings: 0, newToday: 0, fresher: 0 })
const routes: Record<string, unknown> = {
  '/api/me': { id: 'u1', email: 'a@x.com', name: 'Asha', avatarUrl: null, aiConsent: false, profileStatus: 'CONFIRMED', consentRequired: false, privacyVersion: 'x' },
  '/api/applications': [],
  '/api/companies': { companies: 2, openings: 60, newToday: 3, checkedAt: new Date().toISOString(), items: [co({}), wipro] },
  '/api/companies/meesho': {
    company: co({}),
    openings: [{ id: 7, title: 'Software Engineer Intern', location: 'Bengaluru', remote: false, applyUrl: 'https://jobs.lever.co/meesho/7', fresherFriendly: true, isNew: true, score: 71, firstSeenAt: '' }],
    contacts: [{ email: 'careers@meesho.com', purpose: 'VERIFY', note: 'Report fake offers here.', sourceUrl: 'https://jobs.lever.co/meesho/7' }],
    referral: { searches: [{ who: 'ALUMNI', url: 'https://www.linkedin.com/search/results/people/?keywords=Meesho%20JNTU' }], note: 'Hi [their name]', message: 'Thank you for connecting' },
  },
  '/api/companies/wipro': { company: wipro, openings: [], contacts: [], referral: { searches: [], note: '', message: '' } },
}
const spy = vi.fn(async (url: string, init?: RequestInit) => ({ ok: true, status: 200, json: async () => (init?.method === 'POST' ? { id: 1 } : routes[url] ?? {}) }))

beforeEach(() => {
  setToken('a.b.c')
  spy.mockClear()
  vi.stubGlobal('fetch', spy)
})
afterEach(() => setToken(null))

function renderAt(path: string) {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}><AppRoutes /></MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('companies', () => {
  it('lists new openings, searches and filters, and is honest about companies without a feed', async () => {
    renderAt('/jobs/companies')
    expect(await screen.findByText('3 new since yesterday')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Wipro/ })).toHaveTextContent('Check on their careers page')
    fireEvent.click(screen.getByRole('button', { name: 'New today' }))
    expect(screen.queryByRole('link', { name: /Wipro/ })).toBeNull()
    fireEvent.change(screen.getByLabelText('Search companies'), { target: { value: 'zzz' } })
    expect(screen.getByText(/No companies match/)).toBeInTheDocument()
  })

  it('shows openings, what each email is for, and referral searches that open LinkedIn', async () => {
    renderAt('/jobs/companies/meesho')
    expect(await screen.findByRole('heading', { name: 'Software Engineer Intern' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'I applied' }))
    await waitFor(() => expect(spy.mock.calls.some(([u, i]) => u === '/api/applications' && String(i?.body).includes('"jobId":7'))).toBe(true))

    fireEvent.click(screen.getByRole('tab', { name: 'Hiring emails' }))
    expect(screen.getByText('To check if a recruiter is real')).toBeInTheDocument()
    expect(screen.getByText('Report fake offers here.')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('tab', { name: 'Referral' }))
    const alumni = screen.getByRole('link', { name: /Seniors from your college/ })
    expect(alumni).toHaveAttribute('href', expect.stringContaining('https://www.linkedin.com/search/results/people/'))
    expect(alumni).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('says so when a company publishes no feed and no email', async () => {
    renderAt('/jobs/companies/wipro')
    expect(await screen.findByText(/doesn't publish a public job feed/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('tab', { name: 'Hiring emails' }))
    expect(screen.getByText(/hasn't published a hiring email/)).toBeInTheDocument()
  })
})
