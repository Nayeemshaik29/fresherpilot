import { expect, test } from '@playwright/test'

/** The landing hero animates things in from outside their box; the page must never become wider than the phone. */
test('landing stays inside the screen while it animates', async ({ page }) => {
  await page.route('**/api/**', (r) => r.fulfill({ json: {} }))
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Real jobs. No scams, bro.')
  for (let i = 0; i < 12; i++) {
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBe(0)
    await page.waitForTimeout(300)
  }
  await expect(page.getByText("Scam. Don't pay.")).toBeVisible()
})
