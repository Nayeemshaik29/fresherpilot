import { expect, test, type Route } from '@playwright/test'

/** Buying Pro with a stand-in for Razorpay's window: our app must send exactly what Razorpay returned to our server. */
test('buy Pro, then it shows as active', async ({ page }) => {
  let plan = { available: true, live: false, pro: false, proUntil: null as string | null, priceRupees: 79, days: 30, freeInterviewsPerMonth: 3, interviewsThisMonth: 3, payments: [] as unknown[] }
  let confirmed: unknown = null
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('https://checkout.razorpay.com/v1/checkout.js', (r) => r.fulfill({ contentType: 'text/javascript', body: `
    window.Razorpay = function (o) { this.o = o; window.__rzp = o }
    window.Razorpay.prototype.on = function () {}
    window.Razorpay.prototype.open = function () { var o = this.o; setTimeout(function () { o.handler({ razorpay_order_id: o.order_id, razorpay_payment_id: 'pay_Fake1234567', razorpay_signature: 'ab'.repeat(32) }) }, 50) }` }))
  await page.route('**/api/**', (r: Route) => {
    const { pathname } = new URL(r.request().url())
    if (pathname === '/api/me') return r.fulfill({ json: { id: 'u1', email: 'p@example.com', name: 'Priya', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED', consentRequired: false } })
    if (pathname === '/api/billing') return r.fulfill({ json: plan })
    if (pathname === '/api/billing/checkout') return r.fulfill({ json: { keyId: 'rzp_test_x', orderId: 'order_Fake12345', amount: 7900, currency: 'INR', name: 'Priya', email: 'p@example.com' } })
    if (pathname === '/api/billing/confirm') {
      confirmed = r.request().postDataJSON()
      plan = { ...plan, pro: true, proUntil: '2027-01-04T00:00:00Z', payments: [{ paymentId: 'pay_Fake1234567', amountRupees: 79, paidAt: '2026-12-05T00:00:00Z', days: 30 }] }
      return r.fulfill({ json: plan })
    }
    return r.fulfill({ json: {} })
  })
  await page.goto('/pricing')
  await expect(page.getByText('Test mode: no real money is taken.')).toBeVisible()
  await page.getByRole('button', { name: 'Get Pro for ₹79' }).click()
  await expect(page.getByText('Payment received. Pro is on. Thank you!')).toBeVisible()
  expect(confirmed).toEqual({ orderId: 'order_Fake12345', paymentId: 'pay_Fake1234567', signature: 'ab'.repeat(32) })
  expect(await page.evaluate(() => (window as unknown as { __rzp: { amount: number; currency: string; name: string } }).__rzp)).toMatchObject({ amount: 7900, currency: 'INR', name: 'NoScamBro' })
  await expect(page.getByText(/You have Pro until/)).toBeVisible()
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Profile' }).click()
  await expect(page.getByText(/Pro until/)).toBeVisible()
})

test('legal pages Razorpay checks are public and linked from the home page', async ({ page }) => {
  await page.route('**/api/**', (r) => r.fulfill({ json: {} }))
  await page.goto('/')
  for (const [name, heading] of [['About', 'About NoScamBro'], ['Pricing', 'Pricing'], ['Contact', 'Contact us'], ['Terms', 'Terms'], ['Refunds and cancellation', 'Refunds and cancellation'], ['Privacy', 'Privacy notice']]) {
    await page.goto('/')
    await page.getByRole('navigation', { name: 'About NoScamBro' }).getByRole('link', { name, exact: true }).click()
    await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible()
  }
})
