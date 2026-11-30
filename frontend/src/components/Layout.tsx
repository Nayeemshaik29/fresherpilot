import { Outlet } from 'react-router-dom'
import { BottomNav } from './BottomNav'

export function Layout() {
  return (
    <div className="min-h-dvh pt-safe" style={{ paddingLeft: 'var(--safe-left)', paddingRight: 'var(--safe-right)' }}>
      <main className="mx-auto max-w-lg px-4 pt-4 pb-nav">
        <Outlet />
      </main>
      <BottomNav />
    </div>
  )
}
