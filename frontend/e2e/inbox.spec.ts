import { expect, test, type Route } from '@playwright/test'

/** Inbox on real mobile engines, mocked API: scam alert on Home → blocked scam → reply flow with confirm. */
test('scam alerts are loud and replies need an explicit confirm', async ({ page }) => {
  const sent: unknown[] = []
  const emails = [
    { id: 1, fromName: 'Acme Talent', fromEmail: 'talent@acme.com', subject: 'Interview for SDE 1', receivedAt: new Date().toISOString(), category: 'INTERVIEW', company: 'Acme', role: 'SDE 1', summary: 'Pick an interview slot.', needsReply: true, deadline: 'Friday', scamRisk: 'NONE', scamReasons: [], status: 'NEW' },
    { id: 2, fromName: 'TCS HR', fromEmail: 'tcs.hr.jobs@gmail.com', subject: 'Offer letter', receivedAt: new Date().toISOString(), category: 'SCAM', company: 'TCS HR', role: null, summary: 'Likely job scam.', needsReply: false, deadline: null, scamRisk: 'HIGH', scamReasons: ['Asks you to pay money (a fee or deposit). Real employers never charge freshers to apply or join.'], status: 'NEW' },
  ]
  const json = (r: Route, body: unknown, status = 200) => r.fulfill({ status, contentType: 'application/json', body: body === null ? '' : JSON.stringify(body) })
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/health', (r) => json(r, { status: 'UP', version: 'e2e', time: '' }))
  await page.route('**/api/me', (r) => json(r, { id: 'u1', email: 'p@example.com', name: 'Ravi', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED' }))
  await page.route('**/api/jobs/feed**', (r) => json(r, { state: 'READY', items: [], hasMore: false, matchedAt: null }))
  await page.route('**/api/skills/gaps', (r) => json(r, { state: 'NO_MATCHES', matchedJobs: 0, gaps: [], strengths: [] }))
  await page.route('**/api/learn/progress', (r) => json(r, { streak: { current: 0, longest: 0, activeToday: false }, roadmaps: [], today: null }))
  await page.route('**/api/gmail/status', (r) => json(r, { available: true, connected: true, email: 'ravi@gmail.com', lastSyncAt: new Date().toISOString(), syncing: false }))
  await page.route('**/api/inbox?filter=*', (r) => {
    const f = new URL(r.request().url()).searchParams.get('filter')
    return json(r, f === 'scams' ? emails.filter((e) => e.category === 'SCAM') : f === 'needs_reply' ? emails.filter((e) => e.needsReply && e.status === 'NEW') : emails)
  })
  await page.route(/\/api\/inbox\/\d+$/, (r) => {
    const e = emails.find((x) => x.id === Number(r.request().url().split('/').at(-1)))!
    return json(r, { email: e, body: e.id === 1 ? 'Hi Ravi, please pick a slot for Friday.' : 'Pay Rs 4999 deposit on WhatsApp.', replyTo: null })
  })
  await page.route('**/api/inbox/1/draft', (r) => json(r, { to: 'talent@acme.com', subject: 'Re: Interview for SDE 1', body: 'Thank you for the invitation.', draftedBy: 'template' }))
  await page.route('**/api/inbox/1/send', (r) => {
    sent.push(r.request().postDataJSON())
    emails[0].status = 'REPLIED'
    return json(r, null, 204)
  })

  await page.goto('/')
  await expect(page.getByText('1 email looks like a scam')).toBeVisible()
  await page.getByText('1 email looks like a scam').click()

  await page.getByRole('tab', { name: 'Scam alerts' }).click()
  await page.getByRole('link', { name: /Offer letter/ }).click()
  await expect(page.getByRole('alert')).toContainText('Likely job scam')
  await expect(page.getByRole('link', { name: 'cybercrime.gov.in' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Draft a reply' })).toHaveCount(0)

  await page.getByRole('link', { name: 'Inbox', exact: true }).first().click()
  await page.getByRole('link', { name: /Interview for SDE 1/ }).click()
  await page.getByRole('button', { name: 'Draft a reply' }).click()
  await page.getByLabel('Message').fill('Thank you! Friday 11am works for me.')
  await page.getByRole('button', { name: 'Send' }).click()
  expect(sent).toHaveLength(0)
  await page.getByRole('button', { name: 'Yes, send' }).click()
  await expect(page.getByText('You replied to this email.')).toBeVisible()
  expect(sent).toEqual([{ subject: 'Re: Interview for SDE 1', body: 'Thank you! Friday 11am works for me.', acknowledgeRisk: false }])
})
