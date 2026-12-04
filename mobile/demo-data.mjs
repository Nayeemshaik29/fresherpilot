// Snapshot of today's openings for the offline demo app, taken from a running local backend and its database.
//   node mobile/demo-data.mjs <out.json>      (backend on :8090 with dev login, database container running)
import { execFileSync } from 'node:child_process'
import { readFileSync, writeFileSync } from 'node:fs'

const API = process.env.API ?? 'http://localhost:8090'
const json = { 'Content-Type': 'application/json' }
const { token } = await (await fetch(`${API}/api/auth/dev-login`, { method: 'POST', headers: json, body: JSON.stringify({ email: 'demo-snapshot@example.com', name: 'Snapshot', acceptPrivacy: true }) })).json()
const get = async (p) => (await fetch(API + p, { headers: { Authorization: `Bearer ${token}` } })).json()
const extra = new Map(JSON.parse(execFileSync('docker', ['exec', 'fresherpilot-postgres-1', 'psql', '-U', 'fresherpilot', '-tAc', "select json_agg(json_build_array(id, skills, min_years, posted_at, salary)) from jobs where board is not null"], { maxBuffer: 1e9 })).map(([id, ...x]) => [id, x]))

const overview = await get('/api/companies')
const companies = [], jobs = []
for (const c of overview.items) {
  const d = await get(`/api/companies/${c.id}`)
  companies.push({ id: c.id, name: c.name, careersUrl: c.careersUrl, live: c.live, contacts: d.contacts })
  for (const o of d.openings) {
    const [skills, minYears, postedAt, salary] = extra.get(o.id) ?? [[], null, null, null]
    jobs.push({ id: o.id, title: o.title, company: c.name, companyId: c.id, location: o.location, remote: o.remote, applyUrl: o.applyUrl, salary, postedAt, fresher: o.fresherFriendly, isNew: o.isNew, firstSeenAt: o.firstSeenAt, skills, minYears })
  }
}
// The server's own spellings, read from its source so the demo can't drift from it.
const java = (f) => readFileSync(new URL(`../backend/src/main/java/in/fresherpilot/${f}`, import.meta.url), 'utf8')
const names = (src) => Object.fromEntries([...src.matchAll(/\badd\(("(?:[^"\\]|\\.)*"(?:,\s*"(?:[^"\\]|\\.)*")+)\)/g)].map((m) => { const [name, ...spellings] = JSON.parse(`[${m[1]}]`); return [name, spellings] }))
const closest = Object.fromEntries([...java('interview/InterviewPlanner.java').matchAll(/Map\.entry\("([^"]+)", "([^"]+)"\)/g)].map((m) => [m[1], m[2]]))
const out = { date: overview.checkedAt, companies, jobs, skills: names(java('profile/SkillCatalog.java')), cities: names(java('profile/CityCatalog.java')), closest }
writeFileSync(process.argv[2], JSON.stringify(out))
console.log(`${companies.length} companies, ${jobs.length} openings, ${Object.keys(out.skills).length} skills, ${Object.keys(out.cities).length} cities, ${Object.keys(closest).length} topic links, checked ${out.date}`)
