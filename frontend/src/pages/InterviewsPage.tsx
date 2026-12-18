import { ArrowLeft, ArrowRight, Mic, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { StaggerItem } from '@/components/StaggerItem'
import { Button } from '@/components/ui/button'
import { ApiError } from '@/lib/api'
import { isProRequired } from '@/lib/billing'
import { errorMessage } from '@/lib/errors'
import { ProNeeded } from './PricingPage'
import { type InterviewSummary, useDeleteInterview, useInterviews, useStartInterview } from '@/lib/interview'
import { timeAgo } from '@/lib/jobs'

/** Start a mock interview (?job=ID practises for one job), continue an open one, or look back. */
export function InterviewsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const job = Number(params.get('job')) || null
  const past = useInterviews()
  const start = useStartInterview()
  const needsProfile = start.error instanceof ApiError && start.error.code === 'profile_needed'

  return (
    <div className="space-y-6">
      <Link to="/learn" className="inline-flex min-h-11 items-center gap-1 text-sm font-medium"><ArrowLeft className="size-4" aria-hidden />{t('learn.title')}</Link>
      <section className="space-y-4 rounded-2xl bg-teal-deep p-5 text-pearl dark:border">
        <h1 className="flex items-center gap-2 text-3xl font-extrabold tracking-tight"><Mic className="size-6 text-lime" aria-hidden />{t('interview.title')}</h1>
        <p className="text-pearl/85">{t(job ? 'interview.introJob' : 'interview.intro')}</p>
        <button
          type="button"
          disabled={start.isPending}
          onClick={() => start.mutate(job, { onSuccess: (i) => navigate(`/learn/interview/${i.id}`) })}
          className="flex min-h-14 w-full items-center justify-center gap-2 rounded-xl bg-lime font-bold text-teal-deep disabled:opacity-60"
        >
          {start.isPending ? t('interview.preparing') : t('interview.start')}
        </button>
        {start.isError && !isProRequired(start.error) && <p role="alert" className="text-sm font-medium">{errorMessage(t, start.error)}</p>}
        {needsProfile && <Link to="/onboarding" className="block py-2 text-sm font-semibold underline">{t('home.finishTitle')}</Link>}
      </section>
      {isProRequired(start.error) && <ProNeeded message={errorMessage(t, start.error)} />}

      {(past.data?.length ?? 0) > 0 && (
        <section aria-labelledby="past" className="space-y-2">
          <h2 id="past" className="text-lg font-semibold">{t('interview.past')}</h2>
          <ul className="space-y-2">
            {past.data!.map((i, n) => <StaggerItem as="li" key={i.id} index={n}><Row i={i} /></StaggerItem>)}
          </ul>
        </section>
      )}
    </div>
  )
}

function Row({ i }: { i: InterviewSummary }) {
  const { t, i18n } = useTranslation()
  const remove = useDeleteInterview()
  const title = i.role ? `${i.role}${i.company ? `, ${i.company}` : ''}` : t('interview.general')
  return (
    <div className="flex items-center gap-1 nsb-card p-2 pl-4">
      <Link to={`/learn/interview/${i.id}`} className="flex min-h-14 min-w-0 flex-1 items-center gap-3">
        <span className="min-w-0 flex-1">
          <span className="line-clamp-2 font-semibold">{title}</span>
          <span className="block text-sm text-muted-foreground">
            {timeAgo(i.createdAt, i18n.language)} · {i.finished ? t('interview.pointsOf', { covered: i.covered, total: i.total }) : t('interview.answeredOf', { answered: i.answered, total: i.questions })}
          </span>
        </span>
        {!i.finished && <span className="flex shrink-0 items-center gap-1 rounded-full bg-lime px-2.5 py-1 text-xs font-bold text-teal-deep">{t('interview.continue')}<ArrowRight className="size-3.5" aria-hidden /></span>}
      </Link>
      <Button variant="ghost" size="icon" disabled={remove.isPending} aria-label={t('interview.delete', { title })} onClick={() => window.confirm(t('interview.deleteConfirm')) && remove.mutate(i.id)}><Trash2 /></Button>
    </div>
  )
}
