import { API, DAY_MS, NAUKRI_PROFILE, WEB, type Autofill, type Stored } from './config'
import type { FillResult } from './fill'
import type { JobPage } from './job'
import { isNaukriProfile, type RefreshResult } from './naukri'
import type { PageTools } from './page'

const $ = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T
const status = (text: string, bad = false) => {
  $('status').textContent = text
  $('status').classList.toggle('bad', bad)
}

declare global {
  /** Defined by page.js inside the tab, not in the popup. */
  var fresherpilot: PageTools
}

class Disconnected extends Error {}

async function api<T>(method: string, path: string, body?: unknown): Promise<T> {
  const { token } = await chrome.storage.local.get<Stored>('token')
  if (!token) throw new Disconnected()
  let res: Response
  try {
    res = await fetch(`${API}/api/extension/${path}`, {
      method,
      credentials: 'omit',
      headers: { Authorization: `Bearer ${token}`, ...(body ? { 'Content-Type': 'application/json' } : {}) },
      body: body ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new Error("Can't reach FresherPilot. Check your connection and try again.")
  }
  if (res.status === 401) {
    await chrome.storage.local.remove('token')
    throw new Disconnected()
  }
  if (!res.ok) {
    const problem = (await res.json().catch(() => ({}))) as { detail?: string }
    throw new Error(problem.detail ?? 'Something went wrong. Please try again.')
  }
  return (await res.json()) as T
}

/** The tab the popup was opened on. activeTab lets us see and touch only this one, only now. */
async function currentTab() {
  const [tab] = await chrome.tabs.query({ active: true, currentWindow: true })
  return tab
}

const isSafe = (url: string | undefined) => /^https:\/\/|^http:\/\/(localhost|127\.0\.0\.1)[:/]/.test(url ?? '')

/** `func` is sent to the tab as source text: it may use only its arguments and the `fresherpilot` global. */
async function inPage<A extends unknown[], R>(tabId: number, allFrames: boolean, func: (...args: A) => R, ...args: A) {
  const target = { tabId, allFrames }
  await chrome.scripting.executeScript({ target, files: ['page.js'] })
  const results = await chrome.scripting.executeScript({ target, func, args })
  const values = results.map((r) => r.result as Awaited<R>).filter(Boolean)
  if (!values.length) throw new Error("This page doesn't allow extensions to work on it.")
  return values
}

/** Runs a button's action with the button disabled and errors shown in the popup. */
function onClick(id: string, action: () => Promise<void>) {
  $(id).addEventListener('click', async () => {
    const b = $<HTMLButtonElement>(id)
    b.disabled = true
    status('')
    try {
      await action()
    } catch (e) {
      if (e instanceof Disconnected) {
        await render()
        status('Please connect again.', true)
      } else {
        status(e instanceof Error ? e.message : 'Something went wrong.', true)
      }
    } finally {
      b.disabled = false
    }
  })
}

const LABELS: Record<string, string> = {
  phone: 'phone', currentCity: 'city', linkedinUrl: 'LinkedIn', githubUrl: 'GitHub', portfolioUrl: 'portfolio',
}

onClick('connect', async () => {
  await chrome.tabs.create({ url: `${WEB}/extension/connect` })
  window.close()
})

onClick('fill', async () => {
  const tab = await currentTab()
  if (!tab?.id) return
  const profile = await api<Autofill>('GET', 'autofill')
  const frames = await inPage(tab.id, true, (p: Autofill): FillResult => fresherpilot.fill(p), profile)
  const filled = frames.reduce((n, f) => n + f.filled, 0)
  const missing = [...new Set(frames.flatMap((f) => f.missing))].map((k) => LABELS[k]).filter(Boolean)
  const tip = missing.length ? ` Add your ${missing.join(', ')} in FresherPilot → Profile to fill more.` : ''
  status(filled
    ? `Filled ${filled} ${filled === 1 ? 'field' : 'fields'}, outlined in blue. Check them, attach your resume and submit yourself.${tip}`
    : `No empty fields we recognise here. If the form is embedded from another site, open it in its own tab.${tip}`)
})

onClick('read-job', async () => {
  const tab = await currentTab()
  if (!tab?.id) return
  const [job] = await inPage(tab.id, false, (): JobPage => fresherpilot.readJob())
  $<HTMLInputElement>('role').value = job.role
  $<HTMLInputElement>('company').value = job.company
  $('job-form').dataset.url = job.url
  $('job-form').hidden = false
  $('read-job').hidden = true
  $(job.role ? 'company' : 'role').focus()
})

onClick('save-job', async () => {
  const role = $<HTMLInputElement>('role').value.trim()
  const company = $<HTMLInputElement>('company').value.trim()
  if (!role || !company) return status('Enter the role and the company.', true)
  const applied = $<HTMLInputElement>('applied').checked
  const saved = await api<{ stage: string }>('POST', 'applications', { role, company, url: $('job-form').dataset.url, applied })
  $('job-form').hidden = true
  $('read-job').hidden = false
  status(saved.stage === 'SAVED' ? 'Saved to your application board.' : 'On your board as applied.')
})

onClick('naukri', async () => {
  const tab = await currentTab()
  if (!tab?.id || !isNaukriProfile(tab.url)) {
    await chrome.tabs.create({ url: NAUKRI_PROFILE })
    return window.close()
  }
  status('Refreshing…')
  const [result] = await inPage(tab.id, false, (): Promise<RefreshResult> => fresherpilot.refreshNaukri())
  if (result === 'done') {
    await chrome.storage.local.set({ naukriRefreshedAt: Date.now() } satisfies Stored)
    await render()
    return status('Done. Naukri should now show your profile as updated today.')
  }
  status("Couldn't do it automatically. Click the pencil next to “Resume headline”, then Save.", true)
})

onClick('disconnect', async () => {
  await chrome.storage.local.remove('token')
  await render()
  status('Disconnected from this browser.')
})

$('reminder').addEventListener('change', () =>
  void chrome.storage.local.set({ naukriReminder: $<HTMLInputElement>('reminder').checked } satisfies Stored))

async function render() {
  const s = await chrome.storage.local.get<Stored>(['token', 'naukriReminder', 'naukriRefreshedAt'])
  const tab = await currentTab()
  const usable = isSafe(tab?.url)
  $('signed-out').hidden = Boolean(s.token)
  $('signed-in').hidden = !s.token
  $('page-actions').hidden = !usable
  $('no-page').hidden = usable
  if (usable) $('site').textContent = new URL(tab.url!).hostname

  const last = s.naukriRefreshedAt ?? 0
  const recent = Date.now() - last < DAY_MS
  const onProfile = isNaukriProfile(tab?.url)
  $<HTMLInputElement>('reminder').checked = Boolean(s.naukriReminder)
  $('naukri').textContent = onProfile ? 'Refresh my profile now' : 'Open my Naukri profile'
  $('naukri').hidden = onProfile && recent
  $('naukri-last').textContent = last ? `Last refreshed ${new Date(last).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}.${recent ? ' Once a day is enough.' : ''}` : ''
}

void render()
