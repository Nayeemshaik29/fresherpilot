import { useQuery } from '@tanstack/react-query'
import { ArrowRight } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Card, EmptyState } from '@/components/Card'
import { InstallBanner } from '@/components/InstallBanner'
import { TopJobs } from '@/components/TopJobs'
import { Button } from '@/components/ui/button'
import { api, type Health } from '@/lib/api'
import { useToken } from '@/lib/auth'
import { useMe } from '@/lib/queries'

export function HomePage() {
  const { t } = useTranslation()
  const token = useToken()
  const me = useMe()
  const health = useQuery({ queryKey: ['health'], queryFn: () => api.get<Health>('/api/health'), retry: 1 })
  const firstName = me.data?.name?.split(' ')[0]

  return (
    <div className="space-y-4">
      <header className="flex items-start justify-between gap-2">
        <div>
          <h1 className="text-2xl font-bold">{t('home.title')}</h1>
          <p className="text-muted-foreground">{firstName ? t('home.greetingNamed', { name: firstName }) : t('home.greeting')}</p>
        </div>
        <span
          role="status"
          className={`mt-1 inline-flex shrink-0 items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${
            health.isSuccess ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-500/15 dark:text-emerald-300' : 'bg-muted text-muted-foreground'
          }`}
        >
          <span className={`size-2 rounded-full ${health.isSuccess ? 'bg-emerald-500' : 'bg-slate-400'}`} aria-hidden />
          {health.isSuccess ? t('home.serverOk') : t('home.serverDown')}
        </span>
      </header>

      {!token && (
        <CtaCard title={t('home.signInTitle')} body={t('home.signInBody')} to="/signin" cta={t('home.signInCta')} />
      )}
      {token && me.data?.profileStatus === 'NONE' && (
        <CtaCard title={t('home.finishTitle')} body={t('home.finishBody')} to="/onboarding" cta={t('home.finishCta')} />
      )}
      {token && me.data?.profileStatus === 'DRAFT' && (
        <CtaCard title={t('home.finishTitle')} body={t('home.reviewBody')} to="/onboarding" cta={t('home.finishCta')} />
      )}

      <InstallBanner />
      <TopJobs enabled={Boolean(token) && me.data?.profileStatus === 'CONFIRMED'} />
      <Card title={t('home.emails')}><EmptyState text={t('home.emailsEmpty')} /></Card>
      <Card title={t('home.learning')}><EmptyState text={t('home.learningEmpty')} /></Card>
      <Card title={t('home.skillGap')}><EmptyState text={t('home.skillGapEmpty')} /></Card>
    </div>
  )
}

function CtaCard({ title, body, to, cta }: { title: string; body: string; to: string; cta: string }) {
  return (
    <section className="space-y-3 rounded-2xl bg-primary p-5 text-primary-foreground">
      <h2 className="text-lg font-semibold">{title}</h2>
      <p className="text-sm opacity-90">{body}</p>
      <Button asChild variant="secondary" className="w-full">
        <Link to={to}>
          {cta}
          <ArrowRight aria-hidden />
        </Link>
      </Button>
    </section>
  )
}
