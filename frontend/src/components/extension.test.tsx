import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AppRoutes } from '@/App'
import { setToken } from '@/lib/auth'

const calls: [string, RequestInit | undefined][] = []

beforeEach(() => {
  calls.length = 0
  setToken('a.b.c')
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    calls.push([url, init])
    const body = url === '/api/me'
      ? { id: 'u1', email: 'a@example.com', name: 'Asha', avatarUrl: null, aiConsent: false, profileStatus: 'NONE', consentRequired: false, privacyVersion: 'x' }
      : url === '/api/me/extension-token' ? { token: 'ext.token' }
        : url === '/api/profile/contact' ? { phone: '+91 98765 43210', currentCity: null, linkedinUrl: null, githubUrl: null, portfolioUrl: null } : {}
    return { ok: true, status: 200, json: async () => body }
  }))
})

afterEach(() => {
  setToken(null)
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}><AppRoutes /></MemoryRouter>
    </QueryClientProvider>,
  )
}

const fromExtension = (type: string, origin = window.location.origin) =>
  act(() => void window.dispatchEvent(new MessageEvent('message', { data: { source: 'fresherpilot-extension', type }, origin, source: window })))

describe('extension connect page', () => {
  it('asks for a token only after the extension is found and the user clicks Connect', async () => {
    const post = vi.spyOn(window, 'postMessage')
    renderAt('/extension/connect')
    const button = await screen.findByRole('button', { name: 'Connect' })
    expect(button).toBeDisabled()
    fromExtension('ready', 'https://evil.example')
    expect(button).toBeDisabled()
    fromExtension('ready')
    expect(button).toBeEnabled()
    expect(calls.some(([u]) => u === '/api/me/extension-token')).toBe(false)
    fireEvent.click(button)
    await waitFor(() => expect(post).toHaveBeenCalledWith({ source: 'fresherpilot-web', type: 'token', token: 'ext.token' }, window.location.origin))
    fromExtension('connected')
    expect(await screen.findByRole('status')).toHaveTextContent('Connected')
  })

  it('explains what to do when the extension is not installed', async () => {
    renderAt('/extension/connect')
    expect(await screen.findByRole('alert', undefined, { timeout: 3000 })).toHaveTextContent("can't find the extension")
  })
})

describe('contact details', () => {
  it('loads and saves them from the profile page', async () => {
    renderAt('/profile')
    expect(await screen.findByLabelText('Phone')).toHaveValue('+91 98765 43210')
    fireEvent.change(screen.getByLabelText('Current city'), { target: { value: 'Pune' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save details' }))
    await screen.findByText('Saved.')
    const put = calls.find(([u, i]) => u === '/api/profile/contact' && i?.method === 'PUT')!
    expect(JSON.parse(String(put[1]!.body))).toMatchObject({ phone: '+91 98765 43210', currentCity: 'Pune' })
  })
})
