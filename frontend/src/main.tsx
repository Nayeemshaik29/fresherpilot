import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { registerSW } from 'virtual:pwa-register'
import App from './App'
import './i18n'
import './index.css'
import { DEMO } from './lib/demo'
import { applyTheme, getTheme } from './lib/theme'

applyTheme(getTheme())
if (!DEMO) registerSW({ immediate: true })

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
