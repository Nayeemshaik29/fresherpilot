#!/usr/bin/env node
// Checks every resource URL in /content. Run before merging content changes:
//   node content/check-links.mjs
// Fails only on links that are really dead (404/410 or DNS failure). Many sites answer bots or
// cloud IPs (like CI runners) with 403/429/5xx while working fine in a browser; those are printed as warnings.
import { readdirSync, readFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = dirname(fileURLToPath(import.meta.url))
const DEAD = new Set([404, 410])
const urls = new Set()
const collect = (resources = []) => resources.forEach((r) => urls.add(r.url))

for (const f of readdirSync(join(root, 'roadmaps'))) {
  const rm = JSON.parse(readFileSync(join(root, 'roadmaps', f), 'utf8'))
  rm.steps.forEach((s) => collect(s.resources))
}
const skills = JSON.parse(readFileSync(join(root, 'skills.json'), 'utf8'))
Object.entries(skills).forEach(([k, v]) => k.startsWith('_') || collect(v))

for (const c of JSON.parse(readFileSync(join(root, 'companies.json'), 'utf8'))) urls.add(c.careersUrl)

let dead = 0
let warned = 0
await Promise.all(
  [...urls].map(async (url) => {
    try {
      const res = await fetch(url, {
        redirect: 'follow',
        signal: AbortSignal.timeout(20_000),
        headers: { 'User-Agent': 'Mozilla/5.0 (link checker)' },
      })
      if (DEAD.has(res.status)) {
        dead++
        console.log(`✗ ${res.status} ${url}`)
      } else if (!res.ok) {
        warned++
        console.log(`! ${res.status} ${url} (blocked or rate-limited; check in a browser)`)
      }
    } catch (e) {
      const code = e.cause?.code ?? e.name
      // DNS failure means the site is gone; timeouts/resets are usually transient network noise.
      if (code === 'ENOTFOUND' || code === 'ERR_INVALID_URL') {
        dead++
        console.log(`✗ ${code} ${url}`)
      } else {
        warned++
        console.log(`! ${code} ${url} (network error; retry later)`)
      }
    }
  }),
)
console.log(`${urls.size - dead - warned}/${urls.size} links OK, ${warned} warnings, ${dead} dead`)
process.exit(dead ? 1 : 0)
