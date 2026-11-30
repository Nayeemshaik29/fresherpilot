import type { Page, Route } from '@playwright/test'

type Status = 'NONE' | 'DRAFT' | 'CONFIRMED'

/** In-memory fake of the backend API, enough for the signup → resume → profile flow. */
export async function mockApi(page: Page) {
  const state = {
    signedIn: false,
    status: 'NONE' as Status,
    consent: false,
    profile: null as Record<string, unknown> | null,
    savedBody: null as Record<string, unknown> | null,
  }
  const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
  const authed = (route: Route) => route.request().headers()['authorization'] === 'Bearer e2e.header.signature'

  await page.route('**/api/health', (r) => json(r, { status: 'UP', version: 'e2e', time: new Date().toISOString() }))
  await page.route('**/api/auth/providers', (r) => json(r, { google: true, devLogin: true }))
  await page.route('**/api/auth/dev-login', (r) => {
    state.signedIn = true
    return json(r, { token: 'e2e.header.signature' })
  })
  await page.route('**/api/me', (r) =>
    authed(r)
      ? json(r, { id: 'u1', email: 'priya@example.com', name: 'Priya Sharma', avatarUrl: null, aiConsent: state.consent, profileStatus: state.status })
      : json(r, { code: 'unauthorized' }, 401),
  )
  await page.route('**/api/profile/resume**', async (r) => {
    if (!authed(r)) return json(r, {}, 401)
    if (!r.request().url().includes('consent=true')) return json(r, { code: 'consent_required', detail: 'consent' }, 400)
    state.consent = true
    state.status = 'DRAFT'
    state.profile = {
      fullName: 'Priya Sharma',
      headline: 'Java backend developer (fresher)',
      experienceLevel: 'INTERN',
      skills: ['Java', 'Spring Boot', 'PostgreSQL'],
      targetRoles: ['Java Developer'],
      preferredCities: ['Hyderabad'],
      projects: [{ name: 'Smart Library System', description: 'Spring Boot app', techStack: ['Spring Boot'], url: null }],
      education: [{ degree: 'B.Tech', field: 'CSE', institution: 'KL University', startYear: 2021, endYear: 2025, score: '8.4' }],
      experience: [],
    }
    return json(r, { profile: state.profile, status: 'DRAFT', parsedBy: 'gemini', updatedAt: new Date().toISOString() })
  })
  await page.route('**/api/profile', async (r) => {
    if (!authed(r)) return json(r, {}, 401)
    if (r.request().method() === 'PUT') {
      state.savedBody = r.request().postDataJSON()
      state.profile = state.savedBody
      state.status = 'CONFIRMED'
    }
    if (!state.profile) return json(r, { code: 'not_found' }, 404)
    return json(r, { profile: state.profile, status: state.status, parsedBy: 'gemini', updatedAt: new Date().toISOString() })
  })
  return state
}
