import { chromium, expect, test, type BrowserContext, type Page } from '@playwright/test'
import { cpSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs'
import { createServer, type Server } from 'node:http'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

/**
 * The built extension in real Chromium. One local server plays the PWA connect page (:5173), another the API (:8080)
 * and a third an employer's site. Playwright can't click the toolbar icon (which is what grants activeTab), so the copy
 * under test gets host access to the employer site instead; nothing else in the build is changed.
 */
const CONNECT = `<h1>Connect</h1><script>
  addEventListener('message', e => { if (e.data.source === 'fresherpilot-extension') document.body.dataset[e.data.type] = '1' })
  postMessage({ source: 'fresherpilot-web', type: 'ping' }, location.origin)
</script>`
const FORM = `<h1>Java Developer</h1><form>
  <label for=n>Full name</label><input id=n><label for=e>Email</label><input id=e type=email>
  <label for=p>Phone</label><input id=p>
  <div style="position:absolute;left:-9999px"><input id=trap1 name=phone></div>
  <div style="height:0;overflow:hidden"><input id=trap2 name=phone></div>
  <input id=trap3 name=phone style="opacity:0"><input id=trap4 name=phone style="display:none">
  <button>Apply</button></form><script>document.forms[0].onsubmit = e => { e.preventDefault(); document.body.dataset.submitted = '1' }</script>`

const apiCalls: { method: string; url: string; auth?: string; body: string }[] = []
let revoked = false
const servers: Server[] = []
let ctx: BrowserContext
let popup: Page
let id: string

const serve = (port: number, handler: Parameters<typeof createServer>[1]) =>
  new Promise<number>((ok) => {
    const s = createServer(handler!)
    servers.push(s)
    s.listen(port, 'localhost', () => ok((s.address() as { port: number }).port))
  })
const html = (body: string): Parameters<typeof createServer>[1] => (_req, res) => {
  res.setHeader('Content-Type', 'text/html')
  res.end(body)
}

let site: string

test.beforeAll(async () => {
  await serve(5173, html(CONNECT))
  site = `http://localhost:${await serve(0, html(FORM))}`
  await serve(8080, (req, res) => {
    let body = ''
    req.on('data', (c) => (body += c)).on('end', () => {
      // Same CORS answer as the backend's /api/extension/** rule.
      res.setHeader('Access-Control-Allow-Origin', req.headers.origin ?? '')
      res.setHeader('Access-Control-Allow-Headers', 'authorization, content-type')
      if (req.method === 'OPTIONS') return res.end()
      apiCalls.push({ method: req.method!, url: req.url!, auth: req.headers.authorization, body })
      res.statusCode = revoked ? 401 : 200
      res.setHeader('Content-Type', 'application/json')
      res.end(JSON.stringify(req.url === '/api/extension/autofill'
        ? { fullName: 'Asha Rao', email: 'asha@example.com', phone: '+91 98765 43210', currentCity: null, linkedinUrl: null, githubUrl: null,
            portfolioUrl: null, headline: null, skills: [], degree: null, fieldOfStudy: null, institution: null, graduationYear: null, score: null }
        : { id: 1, stage: 'SAVED' }))
    })
  })

  const dir = mkdtempSync(join(tmpdir(), 'fp-ext-'))
  cpSync('dist', dir, { recursive: true })
  const manifest = JSON.parse(readFileSync(join(dir, 'manifest.json'), 'utf8'))
  expect(manifest.host_permissions).toBeUndefined()
  manifest.host_permissions = [`${site}/*`]
  writeFileSync(join(dir, 'manifest.json'), JSON.stringify(manifest))
  ctx = await chromium.launchPersistentContext('', {
    channel: 'chromium',
    args: [`--disable-extensions-except=${dir}`, `--load-extension=${dir}`],
  })
  const worker = ctx.serviceWorkers()[0] ?? (await ctx.waitForEvent('serviceworker'))
  id = new URL(worker.url()).host
})

test.afterAll(async () => {
  await ctx?.close()
  servers.forEach((s) => s.close())
})

/** The popup as a page, loaded while the employer's tab is in front (so that is "the current tab"). */
async function openPopupOver(tab: Page) {
  popup ??= await ctx.newPage()
  await tab.bringToFront()
  await popup.goto(`chrome-extension://${id}/popup.html`)
  await expect(popup.locator('footer')).toContainText('acts only when you click')
}
const press = (selector: string) => popup.locator(selector).evaluate((b: HTMLElement) => b.click())

test('connect, fill without touching hidden fields, save the job, then handle a revoked token', async () => {
  const tab = await ctx.newPage()
  await tab.goto(`${site}/jobs/1?utm_source=x`)
  await openPopupOver(tab)
  await expect(popup.locator('#connect')).toBeVisible()
  await expect(popup.locator('#signed-in')).toBeHidden()

  const connect = await ctx.newPage()
  await connect.goto('http://localhost:5173/extension/connect')
  await expect(connect.locator('body')).toHaveAttribute('data-ready', '1')
  await connect.evaluate(() => postMessage({ source: 'fresherpilot-web', type: 'token', token: 'ext.jwt' }, location.origin))
  await expect(connect.locator('body')).toHaveAttribute('data-connected', '1')
  await connect.close()

  await openPopupOver(tab)
  await expect(popup.locator('#site')).toHaveText('localhost')
  await press('#fill')
  await expect(popup.locator('#status')).toContainText('Filled 3 fields')
  await expect(tab.locator('#n')).toHaveValue('Asha Rao')
  await expect(tab.locator('#e')).toHaveValue('asha@example.com')
  await expect(tab.locator('#p')).toHaveValue('+91 98765 43210')
  for (const trap of ['#trap1', '#trap2', '#trap3', '#trap4']) expect(await tab.locator(trap).inputValue(), trap).toBe('')
  await expect(tab.locator('body')).not.toHaveAttribute('data-submitted')
  expect(apiCalls.at(-1)).toMatchObject({ method: 'GET', url: '/api/extension/autofill', auth: 'Bearer ext.jwt' })

  await press('#read-job')
  await expect(popup.locator('#role')).toHaveValue('Java Developer')
  await press('#save-job')
  await expect(popup.locator('#status')).toHaveText('Enter the role and the company.')
  await popup.locator('#company').evaluate((i: HTMLInputElement) => { i.value = 'Acme' })
  await press('#save-job')
  await expect(popup.locator('#status')).toHaveText('Saved to your application board.')
  expect(JSON.parse(apiCalls.at(-1)!.body)).toEqual({ role: 'Java Developer', company: 'Acme', url: `${site}/jobs/1`, applied: false })

  revoked = true
  await press('#fill')
  await expect(popup.locator('#connect')).toBeVisible()
  await expect(popup.locator('#status')).toHaveText('Please connect again.')
})

test('a page that is not our connect page cannot plant a token', async () => {
  const tab = await ctx.newPage()
  await tab.goto(`${site}/extension/connect`)
  await tab.evaluate(() => postMessage({ source: 'fresherpilot-web', type: 'token', token: 'attacker' }, location.origin))
  await tab.waitForTimeout(300)
  await openPopupOver(tab)
  expect(await popup.evaluate(() => chrome.storage.local.get('token'))).toEqual({})
})
