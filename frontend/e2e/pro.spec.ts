import { expect, test, type Route } from '@playwright/test'

/** Buying Pro with a stand-in for Cashfree's window: the app must ask our server to check the order, never trust the window. */
test('buy Pro, then it shows as active', async ({ page }) => {
  let plan = { available: true, live: false, pro: false, proUntil: null as string | null, priceRupees: 79, days: 30, freeInterviewsPerMonth: 3, interviewsThisMonth: 3, payments: [] as unknown[] }
  let started: unknown = null
  let confirmed: unknown = null
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('https://sdk.cashfree.com/js/v3/cashfree.js', (r) => r.fulfill({ contentType: 'text/javascript', body: `
    window.Cashfree = function (o) { window.__cfMode = o.mode; return { checkout: function (c) { window.__cf = c; return new Promise(function (res) { setTimeout(function () { res({ paymentDetails: { paymentMessage: 'ok' } }) }, 50) }) } } }` }))
  await page.route('**/api/**', (r: Route) => {
    const { pathname } = new URL(r.request().url())
    if (pathname === '/api/me') return r.fulfill({ json: { id: 'u1', email: 'p@example.com', name: 'Priya', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED', consentRequired: false } })
    if (pathname === '/api/billing') return r.fulfill({ json: plan })
    if (pathname === '/api/billing/checkout') {
      started = r.request().postDataJSON()
      return r.fulfill({ json: { mode: 'sandbox', orderId: 'nsb_0123456789abcdef01234567', paymentSessionId: 'session_fake', amount: 7900 } })
    }
    if (pathname === '/api/billing/confirm') {
      confirmed = r.request().postDataJSON()
      plan = { ...plan, pro: true, proUntil: '2027-01-04T00:00:00Z', payments: [{ paymentId: '5114910002', amountRupees: 79, paidAt: '2026-12-05T00:00:00Z', days: 30 }] }
      return r.fulfill({ json: plan })
    }
    return r.fulfill({ json: {} })
  })
  await page.goto('/pricing')
  await expect(page.getByText('Test mode: no real money is taken.')).toBeVisible()
  const buy = page.getByRole('button', { name: 'Get Pro for ₹79' })
  // Cashfree needs a mobile number: the button waits for a valid one.
  await expect(buy).toBeDisabled()
  await page.getByLabel('Mobile number').fill('98765 43210')
  await buy.click()
  await expect(page.getByText('Payment received. Pro is on. Thank you!')).toBeVisible()
  expect(started).toEqual({ phone: '9876543210' })
  expect(confirmed).toEqual({ orderId: 'nsb_0123456789abcdef01234567' })
  expect(await page.evaluate(() => [(window as unknown as { __cfMode: string }).__cfMode, (window as unknown as { __cf: { paymentSessionId: string } }).__cf.paymentSessionId]))
    .toEqual(['sandbox', 'session_fake'])
  await expect(page.getByText(/You have Pro until/)).toBeVisible()
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Profile' }).click()
  await expect(page.getByText(/Pro until/)).toBeVisible()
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
