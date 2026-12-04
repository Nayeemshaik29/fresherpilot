import { useTranslation } from 'react-i18next'
import { NavLink } from 'react-router-dom'
import { useApplications } from '@/lib/tracker'

/** Jobs tab header: "Find jobs" | "My applications (n)". */
export function JobsNav() {
  const { t } = useTranslation()
  const apps = useApplications()
  const active = (Array.isArray(apps.data) ? apps.data : []).filter((a) => a.stage !== 'REJECTED' && a.stage !== 'SAVED').length
  const cls = ({ isActive }: { isActive: boolean }) =>
    `flex min-h-11 flex-auto items-center justify-center rounded-lg px-2 text-center text-sm font-semibold ${isActive ? 'bg-card shadow-sm dark:bg-secondary' : 'text-muted-foreground'}`
  return (
    <nav aria-label={t('jobs.sections')} className="flex flex-wrap gap-1 rounded-xl bg-muted p-1">
      <NavLink to="/jobs" end className={cls}>{t('jobs.findJobs')}</NavLink>
      <NavLink to="/jobs/companies" className={cls}>{t('jobs.companies')}</NavLink>
      <NavLink to="/jobs/applications" className={cls}>
        {t('jobs.myApplications')}
        {active > 0 && <span className="ml-1.5 rounded-full bg-primary px-1.5 text-xs text-primary-foreground">{active}</span>}
      </NavLink>
    </nav>
  )
}
