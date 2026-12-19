import { expect, test, type Page, type Route } from '@playwright/test'

const TOKEN = 'e2e.header.signature'

const job = (id: number, title: string, extra: Record<string, unknown> = {}) => ({
  id,
  title,
  company: 'Acme',
  location: 'Hyderabad, India',
  remote: false,
  applyUrl: `https://acme.test/jobs/${id}`,
  source: 'greenhouse',
  sourceLabel: 'Company careers page',
  salary: null,
  postedAt: new Date(Date.now() - 2 * 86400_000).toISOString(),
  fresherFriendly: true,
  score: 80 - id,
  matchedSkills: ['Java', 'SQL'],
  missingSkills: ['Docker'],
  reason: 'Uses Java, SQL · Fresher-friendly',
  status: 'NEW',
  ...extra,
})

/** Mocked backend for a signed-in user with a confirmed profile and 3 matches. */
async function mockJobs(page: Page) {
  const jobs = [job(1, 'Junior Java Developer'), job(2, 'Frontend Intern', { remote: true, location: 'Remote' }), job(3, 'Data Analyst Trainee')]
  const json = (r: Route, body: unknown, status = 200) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
  await page.addInitScript((t) => localStorage.setItem('fp-token', t), TOKEN)
  await page.route('**/api/health', (r) => json(r, { status: 'UP', version: 'e2e', time: '' }))
  await page.route('**/api/me', (r) =>
    json(r, { id: 'u1', email: 'p@example.com', name: 'Priya Sharma', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED' }),
  )
  await page.route('**/api/jobs/feed**', (r) => {
    const url = new URL(r.request().url())
    const filter = url.searchParams.get('filter')
    const size = Number(url.searchParams.get('size'))
    let items = jobs.filter((j) => j.status !== 'HIDDEN')
    if (filter === 'saved') items = jobs.filter((j) => j.status === 'SAVED')
    if (filter === 'remote') items = items.filter((j) => j.remote)
    return json(r, { state: 'READY', items: items.slice(0, size), hasMore: false, matchedAt: new Date().toISOString() })
  })
  await page.route(/\/api\/jobs\/\d+\/status$/, (r) => {
    const id = Number(r.request().url().split('/').at(-2))
    const target = jobs.find((j) => j.id === id)!
    target.status = r.request().postDataJSON().status
    return json(r, target)
  })
  await page.route(/\/api\/jobs\/\d+$/, (r) => {
    const id = Number(r.request().url().split('/').at(-1))
    return json(r, { job: jobs.find((j) => j.id === id), description: 'About the role\nBuild Java services. Freshers welcome.' })
  })
  return jobs
}

test('home shows top jobs and the job feed supports details, save and hide', async ({ page }) => {
  const jobs = await mockJobs(page)
  await page.goto('/')
  const top = page.locator('section', { has: page.getByRole('heading', { name: 'Top jobs for you' }) })
  await expect(top.getByText('Junior Java Developer')).toBeVisible()
  await top.getByText('Junior Java Developer').click()

  await expect(page.getByRole('heading', { name: 'Jobs, minus the scams.' })).toBeVisible()
  const first = page.getByRole('article', { name: 'Junior Java Developer' })
  await expect(first.getByRole('img', { name: '79% match' })).toBeVisible()
  await expect(first.getByRole('list', { name: 'Skills to learn' })).toContainText('Docker')
  await expect(first.getByRole('link', { name: /Apply/ })).toHaveAttribute('href', 'https://acme.test/jobs/1')

  await first.getByRole('button', { name: 'Details' }).click()
  await expect(first.getByText('Freshers welcome.')).toBeVisible()

  await first.getByRole('button', { name: 'Save job' }).click()
  await expect(first.getByRole('button', { name: 'Remove from saved' })).toHaveAttribute('aria-pressed', 'true')
  expect(jobs[0].status).toBe('SAVED')

  await page.getByRole('article', { name: 'Data Analyst Trainee' }).getByRole('button', { name: 'Hide this job' }).click()
  await expect(page.getByRole('article', { name: 'Data Analyst Trainee' })).toHaveCount(0)

  await page.getByRole('tab', { name: 'Saved' }).click()
  await expect(page.getByRole('article')).toHaveCount(1)
  await page.getByRole('tab', { name: 'Remote' }).click()
  await expect(page.getByRole('article', { name: 'Frontend Intern' })).toBeVisible()
})
