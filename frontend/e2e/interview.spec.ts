import { expect, test } from '@playwright/test'

// The reload below would let the service worker take over, and its requests skip page.route mocks.
test.use({ serviceWorkers: 'block' })

test('answer by typing, see key points, finish at the top of the review', async ({ page }) => {
  const points = Array.from({ length: 4 }, (_, i) => ({ label: `Key point ${i + 1}`, hit: i === 0 }))
  const q = (position: number, answer: string | null = null) => ({
    position, kind: 'TECHNICAL', topic: 'SQL', question: `What is an index, part ${position + 1}?`, tip: null, answer,
    feedback: answer ? { points, words: 3, sample: 'A sorted structure. '.repeat(30) } : null,
  })
  const interview = (over = {}) => ({ id: 1, role: null, company: null, createdAt: new Date().toISOString(), finished: false, questions: [q(0), q(1)], review: null, ...over })
  await page.addInitScript(() => localStorage.setItem('fp-token', 'e2e.header.signature'))
  await page.route('**/api/**', (r) => {
    const { pathname } = new URL(r.request().url())
    if (pathname === '/api/me') return r.fulfill({ json: { id: 'u1', email: 'p@example.com', name: 'Priya', avatarUrl: null, aiConsent: true, profileStatus: 'CONFIRMED' } })
    if (pathname.endsWith('/finish')) return r.fulfill({ json: interview({ finished: true, questions: [q(0, 'A sorted structure'), q(1)], review: { answered: 1, covered: 1, total: 4, revise: [{ topic: 'SQL', learn: { roadmapId: 'sql', resources: [] } }], ai: null } }) })
    if (pathname.includes('/answers/')) return r.fulfill({ json: q(0, r.request().postDataJSON().answer) })
    if (pathname === '/api/interviews' && r.request().method() === 'GET') return r.fulfill({ json: [] })
    if (pathname.startsWith('/api/interviews')) return r.fulfill({ json: interview() })
    if (pathname === '/api/learn/progress') return r.fulfill({ json: { streak: { current: 0, longest: 0, activeToday: false }, roadmaps: [], today: null } })
    return r.fulfill({ json: {} })
  })
  await page.goto('/learn/interview')
  await page.getByRole('button', { name: 'Start interview' }).click()
  await expect(page.getByRole('heading', { name: 'What is an index, part 1?' })).toBeVisible()
  await page.getByLabel('Your answer').fill('A sorted structure')

  // A reload must not lose a typed answer.
  await page.reload()
  await expect(page.getByLabel('Your answer')).toHaveValue('A sorted structure')
  await page.getByRole('button', { name: 'Check my answer' }).click()
  await expect(page.getByText('You mentioned 1 of 4 key points')).toBeVisible()
  await page.getByText('Sample answer', { exact: true }).click()
  await page.getByRole('button', { name: 'Finish now' }).click()
  await expect(page.getByRole('heading', { name: 'Interview finished' })).toBeInViewport()
  await page.getByRole('link', { name: 'SQL', exact: true }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'SQL & Databases' })).toBeInViewport()
})
