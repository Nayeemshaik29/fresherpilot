import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '@/lib/auth'
import type { Application } from '@/lib/tracker'
import { TrackerPage } from '@/pages/TrackerPage'
import { NotificationSettings } from './NotificationSettings'

afterEach(() => {
  setToken(null)
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

const app = (over: Partial<Application> = {}): Application => ({
  id: 1, jobId: 10, company: 'Acme', role: 'SDE 1', applyUrl: 'https://acme.test/1', stage: 'APPLIED', source: 'JOB',
  notes: null, createdAt: new Date().toISOString(), stageChangedAt: new Date().toISOString(), ...over,
})

function wrap(ui: React.ReactNode) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('TrackerPage', () => {
  it('shows cards in stage columns and moves them with buttons', async () => {
    setToken('a.b.c')
    let state = [app(), app({ id: 2, company: 'Zeta', role: 'Intern', stage: 'INTERVIEW', source: 'EMAIL' })]
    const spy = vi.fn(async (url: string, init?: RequestInit) => {
      if (init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body))
        state = state.map((a) => (a.id === 1 ? { ...a, ...body } : a))
        return { ok: true, status: 200, json: async () => state[0] }
      }
      return { ok: true, status: 200, json: async () => (url === '/api/applications' ? state : []) }
    })
    vi.stubGlobal('fetch', spy)
    wrap(<TrackerPage />)
    const applied = await screen.findByRole('region', { name: /Applied/ })
    expect(within(applied).getByText('SDE 1')).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: /Interview/ })).getByText('from email')).toBeInTheDocument()

    fireEvent.click(within(applied).getByRole('button', { name: 'Move to Assessment' }))
    await waitFor(() => expect(within(screen.getByRole('region', { name: /Assessment/ })).getByText('SDE 1')).toBeInTheDocument())
    const patch = spy.mock.calls.find(([, i]) => i?.method === 'PATCH')!
    expect(patch[0]).toBe('/api/applications/1')
    expect(JSON.parse(String(patch[1]?.body))).toEqual({ stage: 'ASSESSMENT' })
    // Header count = applications past "Saved" and not rejected.
    expect(screen.getByRole('link', { name: /My applications/ })).toHaveTextContent('2')
  })

  it('adds a manual application', async () => {
    setToken('a.b.c')
    const spy = vi.fn(async (_url: string, init?: RequestInit) => ({
      ok: true, status: init?.method === 'POST' ? 201 : 200, json: async () => (init?.method === 'POST' ? app({ id: 3, company: 'Infosys' }) : []),
    }))
    vi.stubGlobal('fetch', spy)
    wrap(<TrackerPage />)
    fireEvent.click(await screen.findByRole('button', { name: 'Add' }))
    fireEvent.change(screen.getByLabelText('Company'), { target: { value: 'Infosys' } })
    fireEvent.change(screen.getByLabelText('Role'), { target: { value: 'Systems Engineer' } })
    fireEvent.click(screen.getByRole('button', { name: 'Add application' }))
    await waitFor(() => expect(spy.mock.calls.some(([u, i]) => u === '/api/applications' && i?.method === 'POST')).toBe(true))
    const post = spy.mock.calls.find(([, i]) => i?.method === 'POST')!
    expect(JSON.parse(String(post[1]?.body))).toMatchObject({ company: 'Infosys', role: 'Systems Engineer', stage: 'APPLIED' })
  })
})

describe('NotificationSettings', () => {
  const settings = { pushAvailable: true, vapidPublicKey: 'BKEY', emailAvailable: true, digestPush: true, digestEmail: false, digestHour: 8, devices: 0 }

  it('on iPhone Safari (not installed) explains to add to Home Screen first', async () => {
    vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1')
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, json: async () => settings })))
    wrap(<NotificationSettings email="ravi@example.com" />)
    expect(await screen.findByText(/add FresherPilot to your Home Screen/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Turn on notifications' })).not.toBeInTheDocument()
  })

  it('email digest is opt-in with a clear consent line, and the hour can be changed', async () => {
    const spy = vi.fn(async (_u: string, init?: RequestInit) => ({
      ok: true, status: 200, json: async () => (init?.method === 'PUT' ? { ...settings, ...JSON.parse(String(init.body)) } : settings),
    }))
    vi.stubGlobal('fetch', spy)
    wrap(<NotificationSettings email="ravi@example.com" />)
    const consent = await screen.findByRole('checkbox', { name: /Email me the digest at ravi@example.com/ })
    expect(consent).toHaveAttribute('aria-checked', 'false')
    fireEvent.click(consent)
    await waitFor(() => expect(consent).toHaveAttribute('aria-checked', 'true'))
    fireEvent.change(screen.getByLabelText('Send it at'), { target: { value: '7' } })
    await waitFor(() => expect(spy.mock.calls.filter(([, i]) => i?.method === 'PUT').map(([, i]) => JSON.parse(String(i?.body))))
      .toEqual([{ digestEmail: true }, { digestHour: 7 }]))
  })

  it('says so when the server has no push or email configured', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, json: async () => ({ ...settings, pushAvailable: false, emailAvailable: false, vapidPublicKey: null }) })))
    wrap(<NotificationSettings email="ravi@example.com" />)
    expect(await screen.findByText(/Notifications aren't set up on this server yet/)).toBeInTheDocument()
    expect(screen.getByText(/Email digests aren't set up/)).toBeInTheDocument()
  })
})
