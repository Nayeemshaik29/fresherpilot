import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { isIos } from '../lib/platform'
import { useInstallPrompt } from '../lib/useInstallPrompt'
import { PlusSquareIcon, ShareIcon } from './Icons'

/** Android: one-tap install via beforeinstallprompt. iOS Safari: step-by-step "Add to Home Screen" guide. */
export function InstallBanner() {
  const { t } = useTranslation()
  const { mode, install } = useInstallPrompt()
  const [dismissed, setDismissed] = useState(false)

  if (dismissed || mode === 'installed') return null

  if (mode === 'android-prompt') {
    return (
      <section aria-label={t('install.cta')} className="rounded-2xl bg-brand-50 p-4 dark:bg-brand-700/20">
        <p className="text-sm">{t('install.androidBody')}</p>
        <div className="mt-3 flex gap-2">
          <button onClick={install} className="min-h-12 rounded-xl bg-brand-600 px-4 font-semibold text-white">
            {t('install.cta')}
          </button>
          <button onClick={() => setDismissed(true)} className="min-h-12 px-4 text-slate-600 dark:text-slate-300">
            {t('install.dismiss')}
          </button>
        </div>
      </section>
    )
  }

  if (mode === 'ios-guide') {
    return (
      <section aria-labelledby="ios-install-title" className="rounded-2xl bg-brand-50 p-4 dark:bg-brand-700/20">
        <h2 id="ios-install-title" className="font-semibold">{t('install.iosTitle')}</h2>
        <ol className="mt-3 space-y-3 text-sm">
          <li className="flex items-center gap-3"><Step n={1} /><ShareIcon className="shrink-0 text-brand-600" />{t('install.iosStep1')}</li>
          <li className="flex items-center gap-3"><Step n={2} /><PlusSquareIcon className="shrink-0 text-brand-600" />{t('install.iosStep2')}</li>
          <li className="flex items-center gap-3"><Step n={3} /><span className="w-6 shrink-0 text-center font-bold text-brand-600">✓</span>{t('install.iosStep3')}</li>
        </ol>
        <button onClick={() => setDismissed(true)} className="mt-3 min-h-12 px-2 text-slate-600 dark:text-slate-300">
          {t('install.dismiss')}
        </button>
      </section>
    )
  }

  // iOS but in Chrome/Firefox etc.: only Safari can install.
  if (typeof navigator !== 'undefined' && isIos(navigator.userAgent, navigator.maxTouchPoints, navigator.platform)) {
    return <p className="rounded-2xl bg-amber-50 p-4 text-sm dark:bg-amber-500/10">{t('install.iosNotSafari')}</p>
  }
  return null
}

function Step({ n }: { n: number }) {
  return (
    <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-brand-600 text-xs font-bold text-white" aria-hidden>
      {n}
    </span>
  )
}
