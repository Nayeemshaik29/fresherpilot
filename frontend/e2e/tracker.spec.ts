import { expect, test, type Route } from '@playwright/test'

/** Apply → "Did you apply? Track it" → card appears in My applications → move it forward. */
test('tracking an application from the job feed and moving it on the board', async ({ page }) => {
  const apps: Record<string, unknown>[] = []
  const json = (r: Route, body: unknown, status = 200) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/health', (r) => json(r, { status: 'UP', version: 'e2e', time: '' }))
  await page.route('**/api/me', (r) => json(r, { id: 'u1', email: 'p@example.com', name: 'Ravi', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED' }))
  await page.route('**/api/jobs/feed**', (r) => json(r, { state: 'READY', hasMore: false, matchedAt: null, items: [{
    id: 5, title: 'Junior Java Developer', company: 'Acme', location: 'Pune', remote: false, applyUrl: 'https://acme.test/jobs/5',
    source: 'greenhouse', sourceLabel: 'Company careers page', salary: null, postedAt: null, fresherFriendly: true, score: 80,
    matchedSkills: ['Java'], missingSkills: [], reason: 'Uses Java', status: 'NEW' }] }))
  await page.route('**/api/applications', (r) => {
    if (r.request().method() === 'POST') {
      const body = r.request().postDataJSON()
      const created = { id: 1, jobId: body.jobId, company: 'Acme', role: 'Junior Java Developer', applyUrl: 'https://acme.test/jobs/5', stage: body.stage,
        source: 'JOB', notes: null, createdAt: new Date().toISOString(), stageChangedAt: new Date().toISOString() }
      apps.push(created)
      return json(r, created, 201)
    }
    return json(r, apps)
  })
  await page.route('**/api/applications/1', (r) => {
    Object.assign(apps[0], r.request().postDataJSON())
    return json(r, apps[0])
  })
  // The "Apply" link opens the employer's site in a new tab; keep the test on our page.
  await page.context().route('https://acme.test/**', (r) => r.fulfill({ status: 200, body: 'ok' }))

  await page.goto('/jobs')
  const card = page.getByRole('article', { name: 'Junior Java Developer' })
  const [popup] = await Promise.all([page.waitForEvent('popup'), card.getByRole('link', { name: /Apply/ }).click()])
  await popup.close()
  await card.getByRole('button', { name: 'Yes, track it' }).click()
  await expect(card.getByText('Added to My applications')).toBeVisible()
  expect(apps[0]).toMatchObject({ jobId: 5, stage: 'APPLIED' })

  await page.getByRole('link', { name: /My applications/ }).click()
  const applied = page.getByRole('region', { name: /Applied/ })
  await expect(applied.getByText('Junior Java Developer')).toBeVisible()
  await applied.getByRole('button', { name: 'Move to Assessment' }).click()
  await expect(page.getByRole('region', { name: /Assessment/ }).getByText('Junior Java Developer')).toBeVisible()
  expect(apps[0].stage).toBe('ASSESSMENT')
})
