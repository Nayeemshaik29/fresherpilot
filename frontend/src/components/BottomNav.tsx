import { m } from 'motion/react'
import { NavLink, useLocation } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { HomeIcon, InboxIcon, JobsIcon, LearnIcon, ProfileIcon } from './Icons'

const items = [
  { to: '/', key: 'home', Icon: HomeIcon },
  { to: '/jobs', key: 'jobs', Icon: JobsIcon },
  { to: '/learn', key: 'learn', Icon: LearnIcon },
  { to: '/inbox', key: 'inbox', Icon: InboxIcon },
  { to: '/profile', key: 'profile', Icon: ProfileIcon },
] as const

export function BottomNav() {
  const { t } = useTranslation()
  const { pathname } = useLocation()
  const active = items.findIndex(({ to }) => (to === '/' ? pathname === '/' : pathname.startsWith(to)))
  return (
    <nav
      aria-label="Main"
      className="fixed inset-x-0 bottom-0 z-20 border-t-[3px] border-[#031a19] bg-[#031a19]"
      style={{ paddingBottom: 'var(--safe-bottom)', paddingLeft: 'var(--safe-left)', paddingRight: 'var(--safe-right)' }}
    >
      <ul className="relative mx-auto grid h-(--nav-height) max-w-lg grid-cols-5">
        {active >= 0 && (
          <m.li
            aria-hidden
            role="presentation"
            className="pointer-events-none absolute inset-y-0 left-0 flex w-1/5 justify-center pt-[8px]"
            initial={false}
            animate={{ x: `${active * 100}%` }}
            transition={{ type: 'spring', stiffness: 420, damping: 34 }}
          >
            <span className="mt-px h-[28px] w-[56px] rounded-xl border-2 border-pearl bg-[#ff9b85]" />
          </m.li>
        )}
        {items.map(({ to, key, Icon }) => (
          <li key={key}>
            <NavLink
              to={to}
              end={to === '/'}
              className={({ isActive }) =>
                `relative flex h-full min-h-12 flex-col items-center justify-start gap-[4px] pt-[10px] text-[min(0.75rem,4vw,15px)] font-medium focus-visible:outline-2 focus-visible:outline-ring ${
                  isActive ? 'text-pearl [&>svg]:text-teal-deep' : 'text-[#cfdad6]'
                }`
              }
            >
              <Icon />
              <span>{t(`nav.${key}`)}</span>
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
