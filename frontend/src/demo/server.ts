/**
 * The offline demo: answers the app's API calls inside the app, from a snapshot of real openings (demo-data.json, made
 * by mobile/demo-data.mjs). Everything the person types stays in this phone's storage. Only in VITE_DEMO=1 builds.
 */
import interviewBank from '../../../content/interview.json'
import skillResources from '../../../content/skills.json'
import type { JobCard, ProfileData } from '@/lib/api'
import { PRIVACY_VERSION } from '@/lib/privacyNotice'
import { roadmaps } from '@/lib/roadmaps'
import { checkAnswer, checkScam, matchJob, parseResume, type Point, type SnapJob } from './rules'

interface SnapCompany { id: string; name: string; careersUrl: string; live: boolean; contacts: unknown[] }
interface Snapshot { date: string; companies: SnapCompany[]; jobs: SnapJob[]; skills: Record<string, string[]>; cities: Record<string, string[]>; closest: Record<string, string> }
interface Question { position: number; kind: string; topic: string | null; question: string; tip: string | null; points: Point[]; sample: string | null; answer: string | null; id: string }
interface Interview { id: number; role: string | null; company: string | null; createdAt: string; finished: boolean; questions: Question[] }
interface App { id: number; jobId: number | null; company: string; role: string; applyUrl: string | null; stage: string; source: string; notes: string | null; createdAt: string; stageChangedAt: string; events: { fromStage: string | null; toStage: string; cause: string; emailId: null; emailSubject: null; createdAt: string }[] }
interface State {
  next: number; user: { email: string; name: string } | null; consent: boolean; profile: ProfileData | null; confirmed: boolean; contact: Record<string, string | null>
  jobs: Record<string, 'SAVED' | 'HIDDEN'>; apps: App[]; plans: Record<string, { startedAt: string; done: string[] }>; days: string[]; interviews: Interview[]
}

const KEY = 'nsb-demo'
const empty = (): State => ({ next: 1, user: null, consent: false, profile: null, confirmed: false, contact: {}, jobs: {}, apps: [], plans: {}, days: [], interviews: [] })
const load = (): State => { try { return { ...empty(), ...JSON.parse(localStorage.getItem(KEY) ?? '{}') } } catch { return empty() } }

let snapshot: Promise<Snapshot> | null = null
const data = () => (snapshot ??= fetch('/demo-data.json').then((r) => r.json() as Promise<Snapshot>))

class Problem extends Error {
  readonly status: number
  readonly code: string
  constructor(status: number, code: string, detail: string) { super(detail); this.status = status; this.code = code }
}
const notFound = () => new Problem(404, 'not_found', 'Not found.')
const istDay = (offset = 0) => new Date(Date.now() + 5.5 * 3600e3 + offset * 86400e3).toISOString().slice(0, 10)

export async function demoFetch(method: string, path: string, body?: BodyInit): Promise<Response> {
  const s = load()
  await new Promise((r) => setTimeout(r, 120))
  try {
    const out = await route(s, await data(), method, new URL(path, 'https://demo.invalid'), body)
    localStorage.setItem(KEY, JSON.stringify(s))
    return out === null ? new Response(null, { status: 204 }) : Response.json(out)
  } catch (e) {
    const p = e instanceof Problem ? e : new Problem(500, 'server_error', 'Something went wrong. Please try again.')
    return Response.json({ code: p.code, detail: p.message }, { status: p.status })
  }
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
type Any = any

async function route(s: State, d: Snapshot, method: string, url: URL, raw?: BodyInit): Promise<unknown> {
  const path = url.pathname.replace(/^\/api/, '')
  const [, a, b, c, e] = path.split('/')
  const body: Any = typeof raw === 'string' ? JSON.parse(raw) : {}
  const call = `${method} ${path}`

  if (call === 'GET /health') return { status: 'UP', version: 'demo', time: new Date().toISOString() }
  if (call === 'GET /auth/providers') return { google: false, devLogin: true }
  if (call === 'POST /auth/dev-login') {
    if (s.user?.email !== body.email) Object.assign(s, empty())
    s.user = { email: body.email, name: body.name }
    return { token: 'demo.demo.demo' }
  }
  if (!s.user) throw new Problem(401, 'unauthorized', 'Please sign in again.')

  const confirmed = s.confirmed ? s.profile : null
  const matches = (): JobCard[] => confirmed ? d.jobs.flatMap((j) => {
    const m = matchJob(confirmed, j, d.cities)
    return m ? [{ id: j.id, title: j.title, company: j.company, location: j.location, remote: j.remote, applyUrl: j.applyUrl, source: 'company', sourceLabel: 'Company careers page', salary: j.salary, postedAt: j.postedAt, fresherFriendly: j.fresher, status: s.jobs[j.id] ?? 'NEW', ...m } as JobCard] : []
  }).sort((x, y) => y.score - x.score).slice(0, 200) : []

  switch (a) {
    case 'me': {
      if (call === 'GET /me') return { id: 'demo', email: s.user.email, name: s.user.name, avatarUrl: null, aiConsent: false, profileStatus: !s.profile ? 'NONE' : s.confirmed ? 'CONFIRMED' : 'DRAFT', consentRequired: !s.consent, privacyVersion: PRIVACY_VERSION }
      if (call === 'POST /me/consent') { s.consent = true; return null }
      if (call === 'DELETE /me') { Object.assign(s, empty()); return null }
      if (call === 'POST /me/sign-out-everywhere') return null
      break
    }
    case 'profile': {
      const view = () => ({ profile: s.profile, status: s.confirmed ? 'CONFIRMED' : 'DRAFT', parsedBy: 'basic', updatedAt: new Date().toISOString() })
      if (b === 'contact') {
        if (method === 'PUT') s.contact = Object.fromEntries(Object.entries(body as Record<string, string>).map(([k, v]) => [k, v || null]))
        return { phone: null, currentCity: null, linkedinUrl: null, githubUrl: null, portfolioUrl: null, ...s.contact }
      }
      if (b === 'resume') {
        const text = await pdfText((raw as FormData).get('file') as File)
        s.profile = { ...parseResume(text, d.skills, d.cities) }
        s.profile.fullName ??= s.user.name
        s.confirmed = false
        return view()
      }
      if (b === 'skills' && s.profile) { if (!s.profile.skills.includes(body.skill)) s.profile.skills.push(body.skill); return view() }
      if (method === 'PUT') { s.profile = body; s.confirmed = true; return view() }
      if (!s.profile) throw notFound()
      return view()
    }
    case 'jobs': {
      if (b === 'refresh') return null
      if (b === 'feed') {
        if (!confirmed) return { state: 'NO_PROFILE', items: [], hasMore: false, matchedAt: null }
        const filter = url.searchParams.get('filter'), size = Number(url.searchParams.get('size')), from = Number(url.searchParams.get('page')) * size
        const spellings = confirmed.preferredCities.flatMap((x) => d.cities[x] ?? [x.toLowerCase()])
        const all = matches().filter((j) => (filter === 'saved' ? j.status === 'SAVED' : j.status !== 'HIDDEN') && (filter !== 'remote' || j.remote) && (filter !== 'cities' || spellings.some((x) => j.location?.toLowerCase().includes(x))))
        return { state: 'READY', items: all.slice(from, from + size), hasMore: all.length > from + size, matchedAt: d.date }
      }
      const job = matches().find((j) => j.id === Number(b))
      if (!job) throw notFound()
      if (c !== 'status') return { job, description: 'The demo app does not include full job descriptions. Tap Apply to read the posting on the company\'s own page.' }
      if (body.status === 'NEW') delete s.jobs[job.id]
      else s.jobs[job.id] = body.status
      if (body.status === 'SAVED' && !s.apps.some((x) => x.jobId === job.id)) addApp(s, { jobId: job.id, company: job.company, role: job.title, applyUrl: job.applyUrl, stage: 'SAVED', source: 'JOB' })
      if (body.status === 'NEW') s.apps = s.apps.filter((x) => !(x.jobId === job.id && x.stage === 'SAVED'))
      return { ...job, status: body.status }
    }
    case 'applications': {
      const app = s.apps.find((x) => x.id === Number(b))
      const { events: _, ...clean } = app ?? ({ events: [] } as unknown as App)
      if (call === 'GET /applications') return s.apps.map(({ events: _e, ...x }) => x).reverse()
      if (call === 'POST /applications') {
        const job = d.jobs.find((j) => j.id === body.jobId)
        const old = job && s.apps.find((x) => x.jobId === job.id)
        if (old) { move(old, body.stage ?? 'APPLIED'); return old }
        return addApp(s, { jobId: job?.id ?? null, company: job?.company ?? body.company, role: job?.title ?? body.role, applyUrl: job?.applyUrl ?? body.applyUrl ?? null, stage: body.stage ?? 'APPLIED', source: job ? 'JOB' : 'MANUAL' })
      }
      if (!app) throw notFound()
      if (c === 'events') return app.events
      if (method === 'DELETE') { s.apps = s.apps.filter((x) => x !== app); return null }
      if (body.notes !== undefined) app.notes = body.notes || null
      if (body.stage) move(app, body.stage)
      return { ...clean, notes: app.notes, stage: app.stage, stageChangedAt: app.stageChangedAt }
    }
    case 'companies': {
      const summary = (x: SnapCompany) => {
        const open = d.jobs.filter((j) => j.companyId === x.id)
        return { id: x.id, name: x.name, careersUrl: x.careersUrl, live: x.live, openings: open.length, newToday: open.filter((j) => j.isNew).length, fresher: open.filter((j) => j.fresher).length, hasContacts: x.contacts.length > 0 }
      }
      if (!b) {
        const items = d.companies.map(summary).sort((x, y) => y.fresher - x.fresher || y.newToday - x.newToday || y.openings - x.openings || x.name.localeCompare(y.name))
        return { companies: items.length, openings: d.jobs.length, newToday: items.reduce((n, x) => n + x.newToday, 0), checkedAt: d.date, items }
      }
      const co = d.companies.find((x) => x.id === b)
      if (!co) throw notFound()
      const scores = new Map(matches().map((m) => [m.id, m.score]))
      return {
        company: summary(co), contacts: co.contacts, referral: referral(co.name, confirmed),
        openings: d.jobs.filter((j) => j.companyId === co.id).map((j) => ({ id: j.id, title: j.title, location: j.location, remote: j.remote, applyUrl: j.applyUrl, fresherFriendly: j.fresher, isNew: j.isNew, score: scores.get(j.id) ?? null, firstSeenAt: j.firstSeenAt })).sort((x, y) => Number(y.fresherFriendly) - Number(x.fresherFriendly) || (y.score ?? -1) - (x.score ?? -1)),
      }
    }
    case 'learn': {
      const rm = roadmaps.find((r) => r.id === c)
      if (b === 'roadmaps') {
        if (!rm) throw notFound()
        const plan = (s.plans[rm.id] ??= { startedAt: new Date().toISOString(), done: [] })
        if (e === 'steps') {
          const step = path.split('/')[5]
          plan.done = plan.done.filter((x) => x !== step)
          if (body.done) { plan.done.push(step); if (!s.days.includes(istDay())) s.days.push(istDay()) }
        }
      }
      return progress(s)
    }
    case 'skills': {
      const m = matches()
      if (m.length < 3) return { state: confirmed ? 'NOT_ENOUGH_DATA' : 'NO_MATCHES', matchedJobs: m.length, gaps: [], strengths: [] }
      const count = (lists: string[][]) => Object.entries(lists.flat().reduce<Record<string, number>>((n, x) => ({ ...n, [x]: (n[x] ?? 0) + 1 }), {})).sort((x, y) => y[1] - x[1]).map(([skill, jobs]) => ({ skill, jobs, percent: Math.round((jobs / m.length) * 100) }))
      return { state: 'READY', matchedJobs: m.length, gaps: count(m.map((j) => j.missingSkills)).slice(0, 8).map((g) => ({ ...g, learn: learnFor(g.skill) })), strengths: count(m.map((j) => j.matchedSkills)).slice(0, 5) }
    }
    case 'interviews': return interviews(s, d, confirmed, method, b, c, path.split('/')[4], body)
    case 'gmail': return { available: false, connected: false, email: null, lastSyncAt: null, syncing: false }
    case 'inbox': {
      if (b !== 'check') return []
      const scam = checkScam(body.from ?? '', body.subject ?? '', body.body)
      if (scam.risk === 'HIGH') return { scam, category: 'SCAM', summary: 'Likely job scam. Do not pay or share personal details.' }
      const t = `${body.subject ?? ''} ${body.body}`
      const category = /regret|unfortunately|other candidates/i.test(t) ? 'REJECTION' : /offer letter|pleased to offer/i.test(t) ? 'OFFER' : /assessment|coding (test|round)|online test|hackerrank/i.test(t) ? 'ASSESSMENT' : /interview/i.test(t) ? 'INTERVIEW' : 'APPLICATION_UPDATE'
      return { scam, category, summary: body.subject || null }
    }
    case 'notifications': return { pushAvailable: false, vapidPublicKey: null, emailAvailable: false, digestPush: false, digestEmail: false, digestHour: 8, devices: 0 }
  }
  throw notFound()
}

function addApp(s: State, x: Pick<App, 'jobId' | 'company' | 'role' | 'applyUrl' | 'stage' | 'source'>) {
  const now = new Date().toISOString()
  const app: App = { ...x, id: s.next++, notes: null, createdAt: now, stageChangedAt: now, events: [{ fromStage: null, toStage: x.stage, cause: 'user', emailId: null, emailSubject: null, createdAt: now }] }
  s.apps.push(app)
  return app
}
function move(app: App, stage: string) {
  if (app.stage === stage) return
  const now = new Date().toISOString()
  app.events.push({ fromStage: app.stage, toStage: stage, cause: 'user', emailId: null, emailSubject: null, createdAt: now })
  Object.assign(app, { stage, stageChangedAt: now })
}

function learnFor(skill: string) {
  const roadmapId = roadmaps.find((r) => r.skills.some((x) => x.toLowerCase() === skill.toLowerCase()))?.id ?? null
  const extra = Object.entries(skillResources as Record<string, unknown>).find(([k]) => k.toLowerCase() === skill.toLowerCase())?.[1]
  const resources = Array.isArray(extra) ? extra : roadmapId ? [] : [{ title: `Free ${skill} tutorials on YouTube`, url: `https://www.youtube.com/results?search_query=${encodeURIComponent(`${skill} tutorial for beginners`)}`, type: 'video' }]
  return { roadmapId, resources }
}

function progress(s: State) {
  const run = (from: number) => { let n = 0; while (s.days.includes(istDay(from - n))) n++; return n }
  const activeToday = s.days.includes(istDay())
  const plans = Object.entries(s.plans).flatMap(([id, p]) => { const r = roadmaps.find((x) => x.id === id); return r ? [{ r, p }] : [] })
  const open = plans.filter(({ r, p }) => p.done.length < r.steps.length).at(-1)
  return {
    streak: { current: run(activeToday ? 0 : -1), longest: Math.max(0, run(activeToday ? 0 : -1)), activeToday },
    roadmaps: plans.map(({ r, p }) => ({ roadmapId: r.id, startedAt: p.startedAt, completedSteps: p.done, totalSteps: r.steps.length, done: p.done.length === r.steps.length })),
    today: open ? { roadmapId: open.r.id, stepId: open.r.steps.find((x) => !open.p.done.includes(x.id))!.id } : null,
  }
}

function referral(company: string, p: ProfileData | null) {
  const people = (words: string) => `https://www.linkedin.com/search/results/people/?keywords=${encodeURIComponent(`${company} ${words}`)}`
  const college = p?.education.map((x) => x.institution).find(Boolean) ?? null, role = p?.targetRoles[0] ?? 'Software Engineer', name = p?.fullName?.split(/\s+/)[0] ?? '[your name]'
  const from = college ? ` from ${college}` : ''
  const note = (f: string) => `Hi [their name], I'm ${name}, a fresher${f}. I'd like to apply for ${role} roles at ${company}. Could I ask you two quick questions about your team?`
  return {
    searches: [...(college ? [{ who: 'ALUMNI', url: people(college) }] : []), { who: 'TEAM', url: people(role) }, { who: 'RECRUITERS', url: people('technical recruiter India') }, { who: 'CAMPUS', url: people('campus hiring India') }],
    note: note(from).length <= 200 ? note(from) : note(''),
    message: `Hi [their name], thank you for connecting.\n\nI'm ${name}, a fresher${from}. I found this opening at ${company}: [paste the job link]. I've worked with ${p?.skills.slice(0, 3).join(', ') || '[your top 3 skills]'}, and my best project is [one line about it].\n\nIf you think I could be a fit, would you be open to referring me? I can send my resume and a short summary to make it easy. If not, I'd still value any advice.\n\nThank you,\n${name}`,
  }
}

const shuffle = <T,>(x: T[]) => x.map((v) => [Math.random(), v] as const).sort((p, q) => p[0] - q[0]).map(([, v]) => v)

function plan(p: ProfileData, jobSkills: string[], recent: Set<string>, closest: Record<string, string>): Question[] {
  const bank = interviewBank as { technical: { id: string; skill: string; question: string; points: Point[]; answer: string }[]; hr: { id: string; question: string; tip: string; points: Point[]; answer: string }[] }
  const project = shuffle(p.projects)
  const [one, two] = [project[0], project[1] ?? project[0]]
  const edu = p.education[0]
  const qs: Omit<Question, 'position' | 'answer'>[] = [
    { id: 'intro', kind: 'INTRO', topic: null, question: 'Tell me about yourself.', tip: 'Aim for about one minute: studies, skills, one project, what you want next.', points: [
      { label: 'Your studies', any: ['studied', 'graduat', 'degree', 'b tech', 'btech', 'bsc', 'b sc', 'bca', 'mca', 'college', 'university', 'final year', 'engineering'] }, { label: 'Your main skills', any: [...p.skills, 'skill'] },
      { label: 'A project you built', any: ['project', 'built', 'developed', 'created'] }, { label: 'What you are looking for', any: ['looking for', 'want', 'interested', 'goal', 'hope', 'would like'] }],
      sample: `I'm ${p.fullName ?? '[your name]'}. I studied ${edu ? [edu.degree, edu.field].filter(Boolean).join(' ') + (edu.institution ? ` from ${edu.institution}` : '') : '[your degree and college]'}. I work mostly with ${p.skills.slice(0, 3).join(', ') || '[your top skills]'}. My favourite project is ${p.projects[0]?.name ?? '[your project]'}: [say in one sentence what it does and what you built yourself]. I'm looking for a ${p.targetRoles[0] ?? 'software developer'} role where I can learn from a good team and do useful work from the start.` },
    { id: 'project-walk', kind: 'PROJECT', topic: one?.name ?? null, question: `Walk me through ${one ? `your project "${one.name}"` : 'a project or assignment you worked on'}. What problem does it solve, and what did you build yourself?`, tip: 'Order: the problem, what you built, the tools, the result.', sample: null, points: [
      { label: 'The problem or who it helps', any: ['problem', 'help', 'users', 'so that', 'allow', 'because', 'needed'] }, { label: 'What you did yourself', any: ['i built', 'i wrote', 'i designed', 'i created', 'i made', 'i developed', 'i implemented', 'i worked', 'my part', 'i added'] },
      { label: 'The tools you used', any: [...(one?.techStack ?? []), 'used', 'using', 'written in'] }, { label: 'A result or a number', any: ['#', 'result', 'deployed', 'live', 'faster', 'finished', 'won', 'used by'] }] },
    { id: 'project-hard', kind: 'PROJECT', topic: two?.name ?? null, question: `What was the hardest problem you faced in ${two ? `"${two.name}"` : 'that project'}, and how did you solve it?`, tip: 'Pick one real problem. Say what you tried, not only the final fix.', sample: null, points: [
      { label: 'What was hard', any: ['hard', 'difficult', 'challeng', 'issue', 'bug', 'error', 'slow', 'crash', 'stuck'] }, { label: 'What you tried', any: ['tried', 'first', 'checked', 'searched', 'read', 'debug', 'looked', 'asked', 'tested'] },
      { label: 'What fixed it', any: ['fixed', 'solved', 'solution', 'changed', 'finally', 'worked', 'replaced'] }, { label: 'What you learned', any: ['learn', 'next time', 'now i', 'since then', 'understood'] }] },
  ]
  const topics = [...new Set([...shuffle(jobSkills), ...shuffle(p.skills), ...shuffle(['Data Structures & Algorithms', 'OOP', 'DBMS', 'Operating Systems', 'Computer Networks', 'Git'])].map((x) => closest[x] ?? x))]
  const tech: typeof bank.technical = []
  for (const again of [false, true]) for (const t of topics) {
    const options = bank.technical.filter((x) => x.skill === t && (again || !recent.has(x.id)) && !tech.some((y) => y.skill === t))
    if (tech.length < 3 && options.length) tech.push(shuffle(options)[0])
  }
  const fresh = bank.hr.filter((x) => !recent.has(x.id)), hr = shuffle(fresh.length ? fresh : bank.hr)[0]
  return [...qs, ...tech.map((x) => ({ id: x.id, kind: 'TECHNICAL', topic: x.skill, question: x.question, tip: null, points: x.points, sample: x.answer })), { id: hr.id, kind: 'HR', topic: null, question: hr.question, tip: hr.tip, points: hr.points, sample: hr.answer }].map((x, position) => ({ ...x, position, answer: null }))
}

function interviews(s: State, d: Snapshot, p: ProfileData | null, method: string, id: string | undefined, action: string | undefined, position: string | undefined, body: Any) {
  const show = (q: Question) => ({ position: q.position, kind: q.kind, topic: q.topic, question: q.question, tip: q.tip, answer: q.answer, feedback: q.answer === null ? null : { points: checkAnswer(q.points, q.answer), words: q.answer.trim().split(/\s+/).length, sample: q.sample } })
  const review = (i: Interview) => {
    const done = i.questions.map(show).filter((q) => q.feedback), hits = (q: (typeof done)[number]) => q.feedback!.points.filter((x) => x.hit).length
    return { answered: done.length, covered: done.reduce((n, q) => n + hits(q), 0), total: done.reduce((n, q) => n + q.feedback!.points.length, 0), revise: done.filter((q) => q.kind === 'TECHNICAL' && hits(q) * 2 <= q.feedback!.points.length).map((q) => ({ topic: q.topic!, learn: learnFor(q.topic!) })), ai: null }
  }
  const view = (i: Interview) => ({ ...i, questions: i.questions.map(show), review: i.finished ? review(i) : null })
  if (!id) {
    if (method === 'GET') return s.interviews.map((i) => { const r = review(i); return { id: i.id, role: i.role, company: i.company, createdAt: i.createdAt, finished: i.finished, answered: r.answered, questions: i.questions.length, covered: r.covered, total: r.total } })
    if (!p) throw new Problem(400, 'profile_needed', 'Save your profile first, so we can ask about your own projects and skills.')
    const job = d.jobs.find((j) => j.id === body.jobId)
    const i: Interview = { id: s.next++, role: job?.title ?? null, company: job?.company ?? null, createdAt: new Date().toISOString(), finished: false, questions: plan(p, job?.skills ?? [], new Set(s.interviews.slice(0, 3).flatMap((x) => x.questions.map((q) => q.id))), d.closest) }
    s.interviews = [i, ...s.interviews].slice(0, 30)
    return view(i)
  }
  const i = s.interviews.find((x) => x.id === Number(id))
  if (!i) throw notFound()
  if (method === 'DELETE') { s.interviews = s.interviews.filter((x) => x !== i); return null }
  if (action === 'answers') { const q = i.questions[Number(position)]; q.answer = String(body.answer).trim(); return show(q) }
  if (action === 'finish') {
    if (!i.questions.some((q) => q.answer)) throw new Problem(400, 'no_answers', 'Answer at least one question first.')
    i.finished = true
  }
  return view(i)
}

/** Reads the resume on the phone itself. */
async function pdfText(file: File): Promise<string> {
  try {
    const pdfjs = await import('pdfjs-dist/legacy/build/pdf.mjs')
    const worker = await import('pdfjs-dist/legacy/build/pdf.worker.min.mjs?url')
    pdfjs.GlobalWorkerOptions.workerSrc = worker.default
    const doc = await pdfjs.getDocument({ data: await file.arrayBuffer() }).promise
    let out = ''
    for (let n = 1; n <= Math.min(doc.numPages, 10); n++) {
      for (const item of (await (await doc.getPage(n)).getTextContent()).items) if ('str' in item) out += item.str + (item.hasEOL ? '\n' : '')
      out += '\n'
    }
    if (out.trim().length < 50) throw new Error('no text')
    return out
  } catch {
    throw new Problem(400, 'unreadable_pdf', "We couldn't read text from this PDF. Try another file, or fill in your details by hand.")
  }
}
