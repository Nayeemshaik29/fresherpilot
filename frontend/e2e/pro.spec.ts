import { expect, test, type Route } from '@playwright/test'

const basePlan = { available: true, live: true, pro: false, proUntil: null as string | null, priceRupees: 79, days: 30, freeInterviewsPerMonth: 3,
  interviewsThisMonth: 3, payments: [] as unknown[], pendingSince: null as string | null, rejectedAt: null as string | null, admin: false }
const me = { id: 'u1', email: 'p@example.com', name: 'Priya', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED', consentRequired: false }

/** Three app buttons and "I've paid": no QR, no UTR box, and the UPI id is never shown. */
test('pay with a UPI app, then say so', async ({ page }) => {
  let plan = { ...basePlan }
  let claimed: unknown = null
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/**', (r: Route) => {
    const { pathname } = new URL(r.request().url())
    if (pathname === '/api/me') return r.fulfill({ json: me })
    if (pathname === '/api/billing') return r.fulfill({ json: plan })
    if (pathname === '/api/billing/checkout') {
      return r.fulfill({ json: { orderId: 'nsb_0123456789abcdef01234567', upiId: 'noscambro@ybl', payeeName: 'NoScamBro', amount: 7900,
        upiLink: 'upi://pay?pa=noscambro%40ybl&pn=NoScamBro&am=79.00&cu=INR&tn=NoScamBro%20Pro%2001234567' } })
    }
    if (pathname === '/api/billing/claim') {
      claimed = r.request().postDataJSON()
      plan = { ...plan, pendingSince: '2026-12-05T10:00:00Z' }
      return r.fulfill({ json: plan })
    }
    return r.fulfill({ json: {} })
  })
  await page.goto('/pricing')
  await page.getByRole('button', { name: 'Get Pro for ₹79' }).click()
  await expect(page.getByRole('link', { name: 'Google Pay' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'PhonePe' })).toHaveAttribute('href', /^phonepe:\/\/pay\?pa=noscambro%40ybl&/)
  await expect(page.getByRole('link', { name: 'Paytm' })).toHaveAttribute('href', /^paytmmp:\/\/pay\?/)
  const panel = page.getByTestId('upi-pay')
  await expect(panel.getByRole('link')).toHaveCount(3)
  await expect(panel.getByRole('img')).toHaveCount(0)
  await expect(panel.getByRole('textbox')).toHaveCount(0)
  await expect(panel).not.toContainText('noscambro@ybl')
  await page.getByRole('button', { name: "I've paid" }).click()
  await expect(page.getByText(/Payment received for checking/).first()).toBeVisible()
  expect(claimed).toEqual({ orderId: 'nsb_0123456789abcdef01234567' })
})

test('the owner approves a payment', async ({ page }) => {
  let reviewed = ''
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/**', (r: Route) => {
    const { pathname } = new URL(r.request().url())
    if (pathname === '/api/me') return r.fulfill({ json: me })
    if (pathname === '/api/billing') return r.fulfill({ json: { ...basePlan, admin: true } })
    if (pathname === '/api/billing/claims') {
      return r.fulfill({ json: reviewed ? [] : [{ orderId: 'nsb_0123456789abcdef01234567', utr: '512345678901', amountRupees: 79, email: 'a@example.com', name: 'Asha', claimedAt: '2026-12-05T10:00:00Z' }] })
    }
    if (pathname.startsWith('/api/billing/claims/')) {
      reviewed = pathname
      return r.fulfill({ status: 204, body: '' })
    }
    return r.fulfill({ json: {} })
  })
  await page.goto('/admin/payments')
  await expect(page.getByText('Note: NoScamBro Pro 01234567')).toBeVisible()
  await expect(page.getByText('UTR 512345678901')).toBeVisible()
  await page.getByRole('button', { name: 'Approve' }).click()
  await expect(page.getByText('Nothing to check right now.')).toBeVisible()
  expect(reviewed).toBe('/api/billing/claims/nsb_0123456789abcdef01234567/approve')
})

test('legal pages payment partners check are public and linked from the home page', async ({ page }) => {
  await page.route('**/api/**', (r) => r.fulfill({ json: {} }))
  await page.goto('/')
  for (const [name, heading] of [['About', 'About NoScamBro'], ['Pricing', 'Pricing'], ['Contact', 'Contact us'], ['Terms', 'Terms'], ['Refunds and cancellation', 'Refunds and cancellation'], ['Privacy', 'Privacy notice']]) {
    await page.goto('/')
    await page.getByRole('navigation', { name: 'About NoScamBro' }).getByRole('link', { name, exact: true }).click()
    await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible()
  }
})
