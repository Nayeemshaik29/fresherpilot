import { expect, test } from '@playwright/test'

/** The PWA shell and learning roadmaps keep working with no network once the service worker is installed. */
test('learn roadmaps open offline after the first visit', async ({ page, context, browserName }) => {
  test.skip(browserName !== 'chromium', "Playwright's WebKit build has no service worker support")
  // No page.route here: Playwright's request interception bypasses the service worker.
  await page.goto('/learn')
  await expect(page.getByRole('heading', { name: 'Free roadmaps' })).toBeVisible()
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready
  })
  // Reload once so the page is controlled by the now-active service worker.
  await page.reload()
  await expect.poll(() => page.evaluate(() => Boolean(navigator.serviceWorker.controller))).toBe(true)

  await context.setOffline(true)
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Learn', exact: true })).toBeVisible()
  await page.getByRole('link', { name: /Git & GitHub/ }).click()
  await expect(page.getByRole('heading', { name: 'Commit, branch, merge' })).toBeVisible()
  await context.setOffline(false)
})
