// Sends testers with different phones, text sizes and goals through the running app, checks every screen they reach,
// and records the screens, taps and problems for the app map (testers/map.mjs).
//   node testers/run.mjs [tester ...]      needs the app on :5174 with dev login and a backend (see CLAUDE.md)
import { AxeBuilder } from '@axe-core/playwright'
import { chromium, devices, webkit } from '@playwright/test'
import { mkdirSync, rmSync, writeFileSync } from 'node:fs'
import { stripVTControlCharacters } from 'node:util'
import { testers } from './testers.mjs'

const WEB = process.env.TESTERS_URL ?? 'http://localhost:5174'
const OUT = new URL('./out/', import.meta.url).pathname
rmSync(OUT, { recursive: true, force: true })
mkdirSync(`${OUT}shots`, { recursive: true })

/** Runs in the page: layout problems a person would notice, independent of what the screen is about. */
function layoutProblems() {
  const out = []
  const doc = document.documentElement
  if (doc.scrollWidth > doc.clientWidth + 1) out.push({ rule: 'sideways-scroll', text: `The page is ${doc.scrollWidth - doc.clientWidth}px wider than the screen` })
  const visible = (e) => { const r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0 && e.checkVisibility?.({ opacityProperty: true, visibilityProperty: true }) !== false }
  const name = (e) => (e.getAttribute('aria-label') || e.innerText || e.tagName).replace(/\s+/g, ' ').trim().slice(0, 50)
  const scroller = (e) => { for (let p = e.parentElement; p && p !== document.body; p = p.parentElement) if (/auto|scroll/.test(getComputedStyle(p).overflowX)) return true; return false }
  const nav = document.querySelector('nav.fixed')?.getBoundingClientRect()
  for (const e of document.querySelectorAll('a, button, input, select, textarea, [role=checkbox], [role=tab], summary')) {
    if (!visible(e)) continue
    const r = e.getBoundingClientRect()
    const inText = e.tagName === 'A' && getComputedStyle(e).display === 'inline'
    const labelled = e.getAttribute('role') === 'checkbox' && document.querySelector(`label[for="${e.id}"]`)
    if (!inText && !labelled && (r.height < 40 || r.width < 32) && !e.closest('.sr-only')) out.push({ rule: 'small-target', text: `"${name(e)}" is only ${Math.round(r.width)}×${Math.round(r.height)}px to tap` })
    if (!scroller(e) && (r.right > doc.clientWidth + 1 || r.left < -1)) out.push({ rule: 'off-screen', text: `"${name(e)}" runs off the side of the screen` })
    if (['BUTTON', 'A'].includes(e.tagName) && e.getAttribute('role') !== 'checkbox' && e.scrollWidth > e.clientWidth + 2 && getComputedStyle(e).display !== 'inline' && e.clientWidth) out.push({ rule: 'text-spills', text: `The text in "${name(e)}" is wider than its button` })
  }
  for (const e of document.querySelectorAll('h1, h2, h3, p, span, label, li')) {
    const s = getComputedStyle(e)
    if (visible(e) && !e.closest('.sr-only, svg') && e.clientWidth && s.overflow === 'hidden' && s.textOverflow === 'ellipsis' && e.scrollWidth > e.clientWidth + 1) out.push({ rule: 'cut-text', text: `Cut off: "${name(e)}"` })
  }
  if (nav && nav.height > innerHeight * 0.2) out.push({ rule: 'big-nav', text: `The bottom bar takes ${Math.round((nav.height / innerHeight) * 100)}% of the screen` })
  return out
}

const run = { date: new Date().toISOString(), testers: [], findings: [] }
const only = process.argv.slice(2)

for (const t of testers.filter((x) => !only.length || only.includes(x.id))) {
  const engine = t.engine === 'webkit' ? webkit : chromium
  const browser = await engine.launch()
  const device = { ...devices[t.device], ...t.context }
  delete device.defaultBrowserType
  const ctx = await browser.newContext({ ...device, reducedMotion: t.reducedMotion ? 'reduce' : 'no-preference', permissions: t.engine === 'webkit' ? [] : ['clipboard-read', 'clipboard-write'] })
  if (t.textSize) await ctx.addInitScript((size) => document.addEventListener('DOMContentLoaded', () => { document.documentElement.style.fontSize = size }), `${t.textSize}%`)
  const page = await ctx.newPage()
  const size = page.viewportSize()
  const record = { ...t, play: undefined, viewport: size, steps: [], reached: false, seconds: 0 }
  let screen = 'landing'
  const seen = new Set()
  const add = (rule, text, extra = {}) => {
    const key = `${t.id}|${screen}|${rule}|${text}`
    if (seen.has(key)) return
    seen.add(key)
    run.findings.push({ tester: t.id, screen, rule, text, ...extra })
  }
  page.on('pageerror', (e) => add('crash', e.message.slice(0, 200)))
  page.on('response', (r) => r.status() >= 400 && r.url().includes('/api/') && !(t.expect ?? []).includes(r.status()) && add('api-error', `${r.request().method()} ${new URL(r.url()).pathname} answered ${r.status()}`))

  const look = async (id, title) => {
    screen = id
    await page.waitForTimeout(900)
    for (const p of await page.evaluate(layoutProblems)) add(p.rule, p.text)
    const axe = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
    for (const v of axe.violations) add(`a11y-${v.id}`, `${v.help}: ${v.nodes.slice(0, 2).map((n) => n.target.join(' ')).join(', ')}`.slice(0, 260))
    const shot = `shots/${t.id}-${String(record.steps.length).padStart(2, '0')}.jpg`
    await page.screenshot({ path: OUT + shot, type: 'jpeg', quality: 70, scale: 'css' })
    record.steps.push({ screen: id, title, shot, taps: [] })
  }
  /** Tap like a finger: scroll it into view, note where it was, tap. */
  const tap = async (locator, label) => {
    const el = typeof locator === 'string' ? page.getByRole('button', { name: locator }).first() : locator.first()
    await el.waitFor({ timeout: 15000 })
    await el.scrollIntoViewIfNeeded()
    const box = await el.boundingBox()
    if (box) record.steps.at(-1)?.taps.push({ x: (box.x + box.width / 2) / size.width, y: (box.y + box.height / 2) / size.height, label: label ?? (await el.innerText().catch(() => '')).replace(/\s+/g, ' ').slice(0, 40) })
    await el.click({ timeout: 8000 })
  }
  const start = Date.now()
  try {
    await page.goto(WEB)
    await t.play({ page, look, tap, add, web: WEB, api: (path, init) => page.evaluate(async ([p, i]) => { const r = await fetch(p, { ...i, headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${localStorage.getItem('fp-token')}` } }); return r.status === 204 ? null : r.json() }, [path, init]) })
    record.reached = true
  } catch (e) {
    add('stuck', `Could not go on: ${stripVTControlCharacters(e.message).split('\n').slice(0, 2).join(' ').slice(0, 220)}`)
    await look('stuck', 'Where the tester got stuck').catch(() => {})
  }
  record.seconds = Math.round((Date.now() - start) / 1000)
  run.testers.push(record)
  await browser.close()
  console.log(`${record.reached ? '✓' : '✗'} ${t.name} (${t.phone}): ${record.steps.length} screens, ${run.findings.filter((f) => f.tester === t.id).length} notes, ${record.seconds}s`)
}
writeFileSync(`${OUT}run.json`, JSON.stringify(run, null, 1))
const group = {}
for (const f of run.findings) (group[`${f.rule} | ${f.screen} | ${f.text}`] ??= []).push(f.tester)
for (const [k, who] of Object.entries(group).sort()) console.log(`${k}  [${who.join(', ')}]`)
