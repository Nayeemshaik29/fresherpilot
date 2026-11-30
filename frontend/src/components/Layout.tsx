import { Outlet, useLocation } from 'react-router-dom'
import { BottomNav } from './BottomNav'

/** Focused flows (sign-in, onboarding) hide the bottom nav. */
const NO_NAV = ['/signin', '/auth/callback', '/onboarding']

export function Layout() {
  const { pathname } = useLocation()
  const showNav = !NO_NAV.some((p) => pathname.startsWith(p))
  return (
    <div className="min-h-dvh pt-safe" style={{ paddingLeft: 'var(--safe-left)', paddingRight: 'var(--safe-right)' }}>
      <main className={`mx-auto max-w-lg px-4 pt-4 ${showNav ? 'pb-nav' : 'pb-6'}`}>
        <Outlet />
      </main>
      {showNav && <BottomNav />}
    </div>
  )
}
