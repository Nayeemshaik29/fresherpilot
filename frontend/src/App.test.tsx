import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { setToken } from '@/lib/auth'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AppRoutes } from './App'

function renderAt(path: string) {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => ({ status: 'UP', version: 't', time: '' }) }))
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

afterEach(() => setToken(null))

describe('app shell', () => {
  it('shows the five bottom-nav tabs', () => {
    renderAt('/')
    const nav = screen.getByRole('navigation', { name: 'Main' })
    for (const label of ['Home', 'Jobs', 'Learn', 'Inbox', 'Profile']) {
      expect(nav).toHaveTextContent(label)
    }
  })

  it('signed-out home explains the app and leads to sign-in', () => {
    renderAt('/')
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Real jobs. No scams, bro.')
    expect(screen.getAllByRole('link', { name: /Sign in/ })[0]).toHaveAttribute('href', '/signin')
  })

  it('signed-in home shows the daily cards and server status', async () => {
    setToken('a.b.c')
    renderAt('/')
    await screen.findByRole('heading', { name: 'Today' })
    expect(screen.getByRole('heading', { name: 'Today' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Top jobs for you' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: "Skills you're missing" })).toBeInTheDocument()
    expect(await screen.findByText('Server online')).toBeInTheDocument()
  })

  it('routes to the Learn tab', async () => {
    renderAt('/learn')
    expect(await screen.findByRole('heading', { name: 'Learn' })).toBeInTheDocument()
  })
})
