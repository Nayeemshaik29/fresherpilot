import { NavLink } from 'react-router-dom'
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
  return (
    <nav
      aria-label="Main"
      className="fixed inset-x-0 bottom-0 z-20 border-t border-slate-200 bg-white/95 backdrop-blur dark:border-slate-800 dark:bg-[#0b0b14]/95"
      style={{ paddingBottom: 'var(--safe-bottom)', paddingLeft: 'var(--safe-left)', paddingRight: 'var(--safe-right)' }}
    >
      <ul className="mx-auto grid h-16 max-w-lg grid-cols-5">
        {items.map(({ to, key, Icon }) => (
          <li key={key}>
            <NavLink
              to={to}
              end={to === '/'}
              className={({ isActive }) =>
                `flex h-full min-h-12 flex-col items-center justify-center gap-0.5 text-xs font-medium focus-visible:outline-2 focus-visible:outline-brand-600 ${
                  isActive ? 'text-brand-600 dark:text-brand-400' : 'text-slate-500 dark:text-slate-400'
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
