// Bundles the extension into dist/ (load it with chrome://extensions → Load unpacked).
//   FP_WEB_ORIGIN / FP_API_ORIGIN  where the PWA and API live (default: local dev)
//   --release                      requires https origins and also writes a zip
import { execFileSync } from 'node:child_process'
import { cpSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { build } from 'esbuild'

const release = process.argv.includes('--release')
const { version } = JSON.parse(readFileSync('package.json', 'utf8'))
const origin = (name, fallback) => {
  const url = new URL(process.env[name] || (release ? `missing-${name}` : fallback))
  if (release && url.protocol !== 'https:') throw new Error(`${name} must be https for a release`)
  return url.origin
}
const web = origin('FP_WEB_ORIGIN', 'http://localhost:5173')
const api = origin('FP_API_ORIGIN', 'http://localhost:8080')

rmSync('dist', { recursive: true, force: true })
mkdirSync('dist')
cpSync('static', 'dist', { recursive: true })
await build({
  entryPoints: ['src/background.ts', 'src/connect.ts', 'src/page.ts', 'src/popup.ts'],
  outdir: 'dist',
  bundle: true,
  format: 'iife',
  target: 'chrome120',
  define: { __WEB_ORIGIN__: JSON.stringify(web), __API_ORIGIN__: JSON.stringify(api) },
})

const icons = { 16: 'icon16.png', 48: 'icon48.png', 128: 'icon128.png' }
writeFileSync('dist/manifest.json', JSON.stringify({
  manifest_version: 3,
  name: 'FresherPilot',
  version,
  description: 'Fill job applications from your FresherPilot profile and save jobs to your board. Acts only when you click.',
  minimum_chrome_version: '120',
  icons,
  action: { default_popup: 'popup.html', default_icon: icons },
  background: { service_worker: 'background.js' },
  // No host permissions: page access comes only from activeTab, i.e. the tab where the user clicked the extension.
  permissions: ['activeTab', 'scripting', 'storage', 'alarms', 'notifications'],
  content_scripts: [{ matches: [`${web}/extension/connect*`], js: ['connect.js'], run_at: 'document_idle' }],
  content_security_policy: {
    extension_pages: `default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src ${api}; base-uri 'none'; form-action 'none'`,
  },
}, null, 2))

if (release) {
  const zip = `fresherpilot-extension-${version}.zip`
  rmSync(zip, { force: true })
  execFileSync('zip', ['-qr', `../${zip}`, '.'], { cwd: 'dist' })
  console.log(`wrote ${zip}`)
}
console.log(`built ${version}: web=${web} api=${api}`)
