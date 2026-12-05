import { expect, test } from '@playwright/test'

/** Android lets people double the text size. Nothing may push the page wider than the phone or the tab bar off it. */
test('text at 200% never makes a page scroll sideways', async ({ page }) => {
  await page.addInitScript(() => document.addEventListener('DOMContentLoaded', () => { document.documentElement.style.fontSize = '200%' }))
  await page.addInitScript(() => location.hash === '#in' && localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/**', (r) => {
    const { pathname } = new URL(r.request().url())
    if (pathname === '/api/auth/providers') return r.fulfill({ json: { google: true, devLogin: true } })
    if (pathname === '/api/me') return r.fulfill({ json: { id: 'u1', email: 'a-long-address@example.com', name: 'Priya Sharma', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED' } })
    return r.fulfill({ status: 404, json: { code: 'not_found', detail: 'Not found.' } })
  })
  for (const path of ['/', '/signin', '/learn', '/#in', '/inbox', '/learn/interview', '/profile', '/jobs', '/pricing', '/scams', '/about', '/terms', '/refunds', '/contact']) {
    await page.goto(path)
    await page.waitForTimeout(500)
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), path).toBeLessThanOrEqual(1)
  }
})
