import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AppRoutes } from '@/App'
import { getToken, setToken } from '@/lib/auth'

afterEach(() => {
  setToken(null)
  vi.unstubAllGlobals()
})

const me = (over: Record<string, unknown> = {}) => ({
  id: 'u1', email: 'ravi@example.com', name: 'Ravi', avatarUrl: null, aiConsent: false, profileStatus: 'NONE',
  consentRequired: true, privacyVersion: '2026-12-05.3', ...over,
})

function mockApi(routes: Record<string, unknown>) {
  const spy = vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`
    const body = key in routes ? routes[key] : routes[url]
    if (body === undefined) return { ok: true, status: 200, json: async () => ({}) }
    return { ok: true, status: body === null ? 204 : 200, json: async () => body }
  })
  vi.stubGlobal('fetch', spy)
  return spy
}

function renderAt(path: string) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('consent gate', () => {
  it('redirects a signed-in user who has not consented, and needs both boxes ticked', async () => {
    setToken('a.b.c')
    const spy = mockApi({ '/api/me': me(), 'POST /api/me/consent': null })
    renderAt('/jobs')
    expect(await screen.findByRole('heading', { name: 'Before we start' })).toBeInTheDocument()
    const accept = screen.getByRole('button', { name: 'Agree and continue' })
    expect(accept).toBeDisabled()
    fireEvent.click(screen.getByRole('checkbox', { name: 'I am 18 years or older.' }))
    expect(accept).toBeDisabled()
    fireEvent.click(screen.getByRole('checkbox', { name: /I have read the privacy notice/ }))
    expect(accept).toBeEnabled()
    fireEvent.click(accept)
    await waitFor(() => expect(spy.mock.calls.some(([u]) => u === '/api/me/consent')).toBe(true))
    const call = spy.mock.calls.find(([u]) => u === '/api/me/consent')!
    expect(JSON.parse(String(call[1]?.body))).toEqual({ version: '2026-12-05.3', adult: true })
  })

  it('takes a new user straight to the resume upload after they agree', async () => {
    setToken('a.b.c')
    let agreed = false
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
      if (url === '/api/me/consent') agreed = true
      return { ok: true, status: url === '/api/me/consent' ? 204 : 200, json: async () => (url === '/api/me' ? me({ consentRequired: !agreed }) : {}) }
    }))
    renderAt('/consent')
    for (const box of await screen.findAllByRole('checkbox')) fireEvent.click(box)
    fireEvent.click(screen.getByRole('button', { name: 'Agree and continue' }))
    expect(await screen.findByRole('heading', { name: 'Upload your resume' })).toBeInTheDocument()
  })

  it('the privacy notice is public', async () => {
    mockApi({})
    renderAt('/privacy')
    expect(await screen.findByRole('heading', { name: 'Privacy notice' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Your rights (DPDP Act 2023)' })).toBeInTheDocument()
    expect(screen.getByText(/Limited Use requirements/)).toBeInTheDocument()
  })
})

describe('Your data', () => {
  it('delete needs DELETE typed, then signs out', async () => {
    setToken('a.b.c')
    const spy = mockApi({ '/api/me': me({ consentRequired: false, profileStatus: 'NONE' }), 'DELETE /api/me': null,
      '/api/notifications/settings': { pushAvailable: false, emailAvailable: false, digestPush: true, digestEmail: false, digestHour: 8, devices: 0 } })
    renderAt('/profile')
    fireEvent.click(await screen.findByRole('button', { name: 'Delete my account' }))
    const forever = screen.getByRole('button', { name: 'Delete forever' })
    expect(forever).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Type DELETE to confirm'), { target: { value: 'delete' } })
    expect(forever).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Type DELETE to confirm'), { target: { value: 'DELETE' } })
    fireEvent.click(forever)
    await waitFor(() => expect(getToken()).toBeNull())
    const call = spy.mock.calls.find(([u, i]) => u === '/api/me' && i?.method === 'DELETE')!
    expect(JSON.parse(String(call[1]?.body))).toEqual({ confirm: 'DELETE' })
  })
})
