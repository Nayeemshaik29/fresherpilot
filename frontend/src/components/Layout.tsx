import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useToken } from '@/lib/auth'
import { useMe } from '@/lib/queries'
import { BottomNav } from './BottomNav'

/** Focused flows (sign-in, onboarding) hide the bottom nav. */
const NO_NAV = ['/signin', '/auth/callback', '/onboarding', '/consent', '/extension']

/** Pages reachable before accepting the privacy notice. */
const CONSENT_FREE = ['/consent', '/privacy', '/signin', '/auth/callback']

export function Layout() {
  const { pathname } = useLocation()
  const token = useToken()
  const me = useMe()
  const showNav = !NO_NAV.some((p) => pathname.startsWith(p))
  const consentFree = CONSENT_FREE.some((p) => pathname.startsWith(p))
  if (me.data?.consentRequired && !consentFree) {
    return <Navigate to="/consent" replace />
  }
  // Signed in but account status not known yet: render nothing, so no page fires API calls before consent is checked.
  const waiting = Boolean(token) && me.isLoading && !consentFree
  return (
    <div className="min-h-dvh pt-safe" style={{ paddingLeft: 'var(--safe-left)', paddingRight: 'var(--safe-right)' }}>
      <main className={`mx-auto max-w-lg px-4 pt-4 ${showNav ? 'pb-nav' : 'pb-6'}`}>
        {waiting ? <div className="h-40 animate-pulse rounded-2xl bg-muted" role="status" aria-label="Loading" /> : <Outlet />}
      </main>
      {showNav && <BottomNav />}
    </div>
  )
}
