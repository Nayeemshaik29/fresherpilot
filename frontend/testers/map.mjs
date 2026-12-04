// Turns testers/out/run.json into the app map: testers/out/map/index.html + screenshots. Run after testers/run.mjs.
import { cpSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'

const here = new URL('./', import.meta.url).pathname
const run = JSON.parse(readFileSync(`${here}out/run.json`, 'utf8'))
const fixed = JSON.parse(readFileSync(`${here}fixed.json`, 'utf8'))
const out = `${here}out/map/`
rmSync(out, { recursive: true, force: true })
mkdirSync(out, { recursive: true })
cpSync(`${here}out/shots`, `${out}shots`, { recursive: true })

const screens = {}
for (const t of run.testers) {
  t.steps.forEach((s, i) => {
    const n = (screens[s.screen] ??= { id: s.screen, title: s.title, col: 0, visits: [] })
    n.visits.push({ tester: t.id, step: i, shot: s.shot, taps: s.taps, w: t.viewport.width, h: t.viewport.height })
  })
}
// Column = one more than every screen that leads to it, so lines run left to right. Returning to a screen doesn't count.
const forward = run.testers.flatMap((t) => t.steps.slice(1).map((s, i) => [t.steps[i].screen, s.screen, !t.steps.slice(0, i + 1).some((x) => x.screen === s.screen)])).filter((e) => e[2])
for (let i = 0; i < Object.keys(screens).length; i++) for (const [a, b] of forward) screens[b].col = Math.max(screens[b].col, screens[a].col + 1)
const data = {
  date: run.date,
  testers: run.testers.map(({ id, name, color, phone, details, goal, reached, seconds, steps }) => ({ id, name, color, phone, details, goal, reached, seconds, path: steps.map((s) => s.screen) })),
  screens: Object.values(screens),
  open: run.findings,
  fixed,
}
const html = readFileSync(`${here}map.template.html`, 'utf8').replace('/*DATA*/null', () => JSON.stringify(data).replace(/</g, '\\u003c'))
writeFileSync(`${out}index.html`, html)
console.log(`${data.screens.length} screens, ${data.testers.length} testers, ${data.open.length} open and ${fixed.length} fixed → ${out}index.html`)
