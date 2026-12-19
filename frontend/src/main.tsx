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
  // A new version waits until the app is in the background, then takes over, so nobody loses a half-typed answer
  // and nobody stays on an old version (nothing used to apply the waiting update).
  const updateSW = registerSW({
    immediate: true,
    onNeedRefresh() {
      const apply = () => {
        if (document.visibilityState === 'hidden') void updateSW(true)
      }
      document.addEventListener('visibilitychange', apply)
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
