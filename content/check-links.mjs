#!/usr/bin/env node
// Checks every resource URL in /content. Run before merging content changes:
//   node content/check-links.mjs
// Some big sites block scripts (403) but work in browsers; those hosts are allow-listed.
import { readdirSync, readFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = dirname(fileURLToPath(import.meta.url))
const BOT_BLOCKED = ['leetcode.com']
const urls = new Set()
const collect = (resources = []) => resources.forEach((r) => urls.add(r.url))

for (const f of readdirSync(join(root, 'roadmaps'))) {
  const rm = JSON.parse(readFileSync(join(root, 'roadmaps', f), 'utf8'))
  rm.steps.forEach((s) => collect(s.resources))
}
const skills = JSON.parse(readFileSync(join(root, 'skills.json'), 'utf8'))
Object.entries(skills).forEach(([k, v]) => k.startsWith('_') || collect(v))

let bad = 0
await Promise.all(
  [...urls].map(async (url) => {
    try {
      const res = await fetch(url, {
        redirect: 'follow',
        signal: AbortSignal.timeout(20_000),
        headers: { 'User-Agent': 'Mozilla/5.0 (link checker)' },
      })
      const blocked = res.status === 403 && BOT_BLOCKED.some((h) => new URL(url).hostname.endsWith(h))
      if (!res.ok && !blocked) {
        bad++
        console.log(`✗ ${res.status} ${url}`)
      }
    } catch (e) {
      bad++
      console.log(`✗ ERR ${url} (${e.message})`)
    }
  }),
)
console.log(`${urls.size - bad}/${urls.size} links OK`)
process.exit(bad ? 1 : 0)
