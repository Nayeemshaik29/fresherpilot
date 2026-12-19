import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { registerSW } from 'virtual:pwa-register'
import App from './App'
import { ErrorBoundary } from './components/ErrorBoundary'
import './i18n'
import './index.css'
import { DEMO } from './lib/demo'
import { applyTheme, getTheme } from './lib/theme'

applyTheme(getTheme())
if (!DEMO) {
  // A new version is applied straight away when the app has only just opened (nothing typed yet, so nothing to lose),
  // otherwise when the app goes to the background. It is also looked for whenever the tab comes back to the front.
  const openedAt = Date.now()
  const updateSW = registerSW({
    immediate: true,
    onNeedRefresh() {
      if (Date.now() - openedAt < 10_000) {
        void updateSW(true)
        return
      }
      const apply = () => {
        if (document.visibilityState === 'hidden') void updateSW(true)
      }
      document.addEventListener('visibilitychange', apply)
    },
    onRegisteredSW(_url, registration) {
      if (!registration) return
      document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible') void registration.update().catch(() => undefined)
      })
    },
  })
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ErrorBoundary>
      <App />
    </ErrorBoundary>
  </StrictMode>,
)
