import { expect, test, type Route } from '@playwright/test'

/** Learn flow on real mobile engines with a mocked API: skill gap → roadmap → step done → streak on Home. */
test('skill gap leads to a roadmap; completing a step lights the streak', async ({ page }) => {
  const state = { started: false, done: [] as string[], skills: ['Java'] }
  const progress = () => ({
    streak: { current: state.done.length ? 1 : 0, longest: state.done.length ? 1 : 0, activeToday: state.done.length > 0 },
    roadmaps: state.started ? [{ roadmapId: 'cloud-basics', startedAt: new Date().toISOString(), completedSteps: state.done, totalSteps: 5, done: false }] : [],
    today: state.started ? { roadmapId: 'cloud-basics', stepId: ['linux', 'docker', 'cloud-concepts', 'kubernetes', 'ci-cd'].find((s) => !state.done.includes(s)) } : null,
  })
  const json = (r: Route, body: unknown) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })

  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/health', (r) => json(r, { status: 'UP', version: 'e2e', time: '' }))
  await page.route('**/api/me', (r) => json(r, { id: 'u1', email: 'p@example.com', name: 'Priya', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED' }))
  await page.route('**/api/jobs/feed**', (r) => json(r, { state: 'READY', items: [], hasMore: false, matchedAt: null }))
  await page.route('**/api/skills/gaps', (r) =>
    json(r, {
      state: 'READY',
      matchedJobs: 10,
      gaps: [{ skill: 'Docker', jobs: 6, percent: 60, learn: { roadmapId: 'cloud-basics', resources: [] } }],
      strengths: [{ skill: 'Java', jobs: 10, percent: 100 }],
    }),
  )
  await page.route('**/api/learn/progress', (r) => json(r, progress()))
  await page.route('**/api/learn/roadmaps/cloud-basics/start', (r) => {
    state.started = true
    return json(r, progress())
  })
  await page.route('**/api/learn/roadmaps/cloud-basics/steps/*', (r) => {
    const stepId = r.request().url().split('/').at(-1)!
    if (r.request().postDataJSON().done) state.done.push(stepId)
    state.started = true
    return json(r, progress())
  })

  await page.goto('/')
  await expect(page.getByText('60% of your matched jobs want Docker')).toBeVisible()
  await page.getByRole('link', { name: 'See your learning plan' }).click()

  await expect(page.getByRole('heading', { name: 'Skills employers want from you' })).toBeVisible()
  await page.getByRole('link', { name: 'Learn: Cloud & DevOps basics' }).click()

  await expect(page.getByRole('heading', { name: 'Cloud & DevOps basics', level: 1 })).toBeVisible()
  await page.getByRole('button', { name: 'Start this roadmap' }).click()
  const linux = page.getByRole('checkbox', { name: 'Mark "Linux command line" as done' })
  await linux.click()
  await expect(linux).toHaveAttribute('aria-checked', 'true')
  await expect(page.getByLabel('1-day learning streak').first()).toBeVisible()

  // Resources are real external links.
  const docker = page.getByRole('list', { name: 'Free resources for Docker' }).getByRole('link').first()
  await expect(docker).toHaveAttribute('href', /^https:\/\/docs\.docker\.com\//)

  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Home' }).click()
  const today = page.locator('section', { has: page.getByRole('heading', { name: "Today's learning task" }) })
  await expect(today.getByText('Docker', { exact: true })).toBeVisible()
  await today.getByRole('button', { name: 'Done' }).click()
  await expect(today.getByText('Cloud concepts with one provider')).toBeVisible()
})
