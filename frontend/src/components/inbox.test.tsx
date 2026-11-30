import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '@/lib/auth'
import type { EmailCard, EmailDetail } from '@/lib/inbox'
import { EmailPage } from '@/pages/EmailPage'
import { InboxPage } from '@/pages/InboxPage'
import { ScamWarning } from './inbox'

afterEach(() => {
  setToken(null)
  vi.unstubAllGlobals()
})

const card = (over: Partial<EmailCard> = {}): EmailCard => ({
  id: 7,
  fromName: 'Acme Talent',
  fromEmail: 'talent@acme.com',
  subject: 'Interview for SDE 1',
  receivedAt: new Date().toISOString(),
  category: 'INTERVIEW',
  company: 'Acme',
  role: 'SDE 1',
  summary: 'They want to schedule an interview.',
  needsReply: true,
  deadline: null,
  scamRisk: 'NONE',
  scamReasons: [],
  status: 'NEW',
  ...over,
})

function mockApi(routes: Record<string, unknown>) {
  const spy = vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url}`
    if (!(key in routes) && !(url in routes)) return { ok: false, status: 404, json: async () => ({ code: 'not_found' }) }
    const body = key in routes ? routes[key] : routes[url]
    return { ok: true, status: body === null ? 204 : 200, json: async () => body }
  })
  vi.stubGlobal('fetch', spy)
  return spy
}

function renderAt(path: string) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/inbox" element={<InboxPage />} />
          <Route path="/inbox/:id" element={<EmailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ScamWarning', () => {
  it('shows reasons and the official reporting link for high risk', () => {
    render(<ScamWarning risk="HIGH" reasons={['Asks you to pay money (a fee or deposit).']} />)
    expect(screen.getByRole('alert')).toHaveTextContent('Likely job scam')
    expect(screen.getByText(/Asks you to pay money/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'cybercrime.gov.in' })).toHaveAttribute('href', 'https://cybercrime.gov.in/')
  })
  it('renders nothing when clean', () => {
    const { container } = render(<ScamWarning risk="NONE" reasons={[]} />)
    expect(container).toBeEmptyDOMElement()
  })
})

describe('InboxPage', () => {
  it('explains the Gmail promise and offers paste-check when not connected', async () => {
    setToken('a.b.c')
    const spy = mockApi({
      '/api/gmail/status': { available: true, connected: false, email: null, lastSyncAt: null, syncing: false },
      'POST /api/inbox/check': { scam: { risk: 'HIGH', score: 6, reasons: ['Asks you to pay money (a fee or deposit).'] }, category: 'SCAM', summary: 'Likely job scam.' },
    })
    renderAt('/inbox')
    expect(await screen.findByText(/never send anything on our own/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Connect Gmail' })).toBeEnabled()
    fireEvent.change(screen.getByLabelText('Email text'), { target: { value: 'Pay Rs 2000 registration fee' } })
    fireEvent.click(screen.getByRole('button', { name: 'Check it' }))
    expect(await screen.findByText('Likely job scam. Do not pay or share personal details.')).toBeInTheDocument()
    expect(spy.mock.calls.some(([u]) => u === '/api/inbox/check')).toBe(true)
  })

  it('lists emails that need a reply when connected', async () => {
    setToken('a.b.c')
    mockApi({
      '/api/gmail/status': { available: true, connected: true, email: 'ravi@gmail.com', lastSyncAt: null, syncing: false },
      '/api/inbox?filter=needs_reply': [card()],
    })
    renderAt('/inbox')
    expect(await screen.findByText('Interview for SDE 1')).toBeInTheDocument()
    expect(screen.getByText(/ravi@gmail.com/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Interview for SDE 1/ })).toHaveAttribute('href', '/inbox/7')
  })
})

describe('EmailPage', () => {
  const detail = (over: Partial<EmailCard> = {}): EmailDetail => ({ email: card(over), body: 'Hi Ravi, please share your availability.', replyTo: null })

  it('needs Draft → edit → Send → confirm before anything is sent', async () => {
    setToken('a.b.c')
    const spy = mockApi({
      'GET /api/inbox/7': detail(),
      'POST /api/inbox/7/draft': { to: 'talent@acme.com', subject: 'Re: Interview for SDE 1', body: 'Thank you!', draftedBy: 'template' },
      'POST /api/inbox/7/send': null,
    })
    renderAt('/inbox/7')
    fireEvent.click(await screen.findByRole('button', { name: 'Draft a reply' }))
    const body = await screen.findByLabelText('Message')
    fireEvent.change(body, { target: { value: 'Thank you! Tuesday 3pm works.' } })
    fireEvent.click(screen.getByRole('button', { name: 'Send' }))
    expect(screen.getByText('Send this reply to talent@acme.com from your Gmail?')).toBeInTheDocument()
    expect(spy.mock.calls.some(([u]) => u === '/api/inbox/7/send')).toBe(false)
    fireEvent.click(screen.getByRole('button', { name: 'Yes, send' }))
    expect(await screen.findByText('Sent from your Gmail.')).toBeInTheDocument()
    const sendCall = spy.mock.calls.find(([u]) => u === '/api/inbox/7/send')!
    expect(JSON.parse(String(sendCall[1]?.body))).toEqual({ subject: 'Re: Interview for SDE 1', body: 'Thank you! Tuesday 3pm works.', acknowledgeRisk: false })
  })

  it('blocks replies to likely scams and asks for acknowledgement on warnings', async () => {
    setToken('a.b.c')
    mockApi({ 'GET /api/inbox/7': detail({ category: 'SCAM', scamRisk: 'HIGH', scamReasons: ['Asks you to pay money.'] }) })
    const first = renderAt('/inbox/7')
    expect(await screen.findByText(/Replying is blocked for likely scams/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Draft a reply' })).not.toBeInTheDocument()
    first.unmount()

    mockApi({
      'GET /api/inbox/7': detail({ scamRisk: 'MEDIUM', scamReasons: ['Replies would go to a different domain.'] }),
      'POST /api/inbox/7/draft': { to: 'talent@acme.com', subject: 'Re: x', body: 'ok', draftedBy: 'ai' },
    })
    renderAt('/inbox/7')
    fireEvent.click(await screen.findByRole('button', { name: 'Draft a reply' }))
    const send = await screen.findByRole('button', { name: 'Send' })
    expect(send).toBeDisabled()
    fireEvent.click(screen.getByRole('checkbox'))
    await waitFor(() => expect(send).toBeEnabled())
  })
})
