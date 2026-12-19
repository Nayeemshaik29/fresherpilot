import { LazyMotion, m, MotionConfig } from 'motion/react'
import { Suspense, useEffect, useState } from 'react'
import { Navigate, Outlet, useLocation, useNavigationType } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { useToken } from '@/lib/auth'
import { DEMO } from '@/lib/demo'
import { useMe } from '@/lib/queries'
import { BottomNav } from './BottomNav'
import { Ticker } from './Ticker'

/** Focused flows (sign-in, onboarding) hide the bottom nav. */
const NO_NAV = ['/signin', '/auth/callback', '/onboarding', '/consent', '/extension', '/learn/interview/']

/** Pages reachable before accepting the privacy notice. */
const CONSENT_FREE = ['/consent', '/privacy', '/signin', '/auth/callback', '/pricing', '/about', '/contact', '/terms', '/refunds', '/scams']

/** The animation features load after the first paint instead of sitting in the main file. */
const loadMotionFeatures = () => import('@/lib/motionFeatures').then((x) => x.default)

export function Layout() {
  const { t } = useTranslation()
  const { pathname, key } = useLocation()
  const token = useToken()
  const me = useMe()
  // 'default' is the router's key for the page the app opened on: it must paint at once, only later ones animate.
  const opened = key === 'default'
  // New pages start at the top; Back keeps the browser's own position.
  const nav = useNavigationType()
  useEffect(() => {
    if (nav !== 'POP') window.scrollTo(0, 0)
  }, [pathname, nav])
  const showNav = !NO_NAV.some((p) => pathname.startsWith(p))
  const consentFree = CONSENT_FREE.some((p) => pathname.startsWith(p))
  if (me.data?.consentRequired && !consentFree) {
    return <Navigate to="/consent" replace />
  }
  // Signed in but account status not known yet: render nothing, so no page fires API calls before consent is checked.
  const waiting = Boolean(token) && me.isLoading && !consentFree
  return (
    <LazyMotion features={loadMotionFeatures} strict>
    <MotionConfig reducedMotion="user">
    <div className="min-h-dvh pt-safe" style={{ paddingLeft: 'var(--safe-left)', paddingRight: 'var(--safe-right)' }}>
      {showNav && <Ticker />}
      <main className={`mx-auto max-w-lg px-4 pt-4 ${showNav ? 'pb-nav' : 'pb-6'}`}>
        {DEMO && pathname !== '/' && <p className="mb-3 rounded-lg bg-secondary px-3 py-2 text-xs text-secondary-foreground">{t('demo.banner')}</p>}
        {waiting ? <Waiting /> : (
          <m.div key={pathname} initial={opened ? false : { opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.22, ease: 'easeOut' }}>
            <Suspense fallback={<div className="h-40 animate-pulse rounded-2xl bg-muted" role="status" aria-label="Loading" />}><Outlet /></Suspense>
          </m.div>
        )}
      </main>
      {showNav && <BottomNav />}
    </div>
    </MotionConfig>
    </LazyMotion>
  )
}

/** First load on the free server can take a while: after 3 s, say why instead of showing an empty box. */
function Waiting() {
  const { t } = useTranslation()
  const [slow, setSlow] = useState(false)
  useEffect(() => {
    const id = window.setTimeout(() => setSlow(true), 3000)
    return () => {
      window.clearTimeout(id)
    }
  }, [])
  return (
    <div role="status" aria-label={t('common.loading')} className="space-y-3">
      <div className="h-40 animate-pulse rounded-2xl bg-muted" />
      {slow && <p className="text-center text-sm text-muted-foreground">{t('common.wakingUp')}</p>}
    </div>
  )
}
