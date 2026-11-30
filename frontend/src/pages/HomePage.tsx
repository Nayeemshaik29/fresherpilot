import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Card, EmptyState } from '../components/Card'
import { InstallBanner } from '../components/InstallBanner'
import { apiGet, type Health } from '../lib/api'

export function HomePage() {
  const { t } = useTranslation()
  const health = useQuery({ queryKey: ['health'], queryFn: () => apiGet<Health>('/api/health'), retry: 1 })

  return (
    <div className="space-y-4">
      <header className="flex items-start justify-between gap-2">
        <div>
          <h1 className="text-2xl font-bold">{t('home.title')}</h1>
          <p className="text-slate-600 dark:text-slate-400">{t('home.greeting')}</p>
        </div>
        <span
          role="status"
          className={`mt-1 inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${
            health.isSuccess ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-500/15 dark:text-emerald-300' : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'
          }`}
        >
          <span className={`size-2 rounded-full ${health.isSuccess ? 'bg-emerald-500' : 'bg-slate-400'}`} aria-hidden />
          {health.isSuccess ? t('home.serverOk') : t('home.serverDown')}
        </span>
      </header>
      <InstallBanner />
      <Card title={t('home.topJobs')}><EmptyState text={t('home.topJobsEmpty')} /></Card>
      <Card title={t('home.emails')}><EmptyState text={t('home.emailsEmpty')} /></Card>
      <Card title={t('home.learning')}><EmptyState text={t('home.learningEmpty')} /></Card>
      <Card title={t('home.skillGap')}><EmptyState text={t('home.skillGapEmpty')} /></Card>
    </div>
  )
}
