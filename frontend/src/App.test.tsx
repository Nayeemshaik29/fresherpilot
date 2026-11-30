import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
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

describe('app shell', () => {
  it('shows the five bottom-nav tabs', () => {
    renderAt('/')
    const nav = screen.getByRole('navigation', { name: 'Main' })
    for (const label of ['Home', 'Jobs', 'Learn', 'Inbox', 'Profile']) {
      expect(nav).toHaveTextContent(label)
    }
  })

  it('home shows the four daily cards and server status', async () => {
    renderAt('/')
    expect(screen.getByRole('heading', { name: 'Today' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Top jobs for you' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: "Skills you're missing" })).toBeInTheDocument()
    expect(await screen.findByText('Server online')).toBeInTheDocument()
  })

  it('routes to the Learn tab', () => {
    renderAt('/learn')
    expect(screen.getByRole('heading', { name: 'Learn' })).toBeInTheDocument()
  })
})
