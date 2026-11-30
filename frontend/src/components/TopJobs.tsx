import { ChevronRight } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { useTopJobs } from '@/lib/jobs'
import { Card, EmptyState } from './Card'

/** Home screen: today's top 5 matches, each linking to the Jobs tab. */
export function TopJobs({ enabled }: { enabled: boolean }) {
  const { t } = useTranslation()
  const top = useTopJobs(enabled)
  const items = top.data?.items ?? []

  let body
  if (!enabled || top.data?.state === 'NO_PROFILE') body = <EmptyState text={t('home.topJobsEmpty')} />
  else if (top.isLoading) body = <div className="h-16 animate-pulse rounded-xl bg-muted" aria-hidden />
  else if (items.length === 0) body = <EmptyState text={top.data?.state === 'MATCHING' ? t('jobs.matching') : t('jobs.empty_all')} />
  else
    body = (
      <ul className="-mx-2 divide-y">
        {items.map((j) => (
          <li key={j.id}>
            <Link to="/jobs" className="flex min-h-14 items-center gap-3 rounded-lg px-2 py-2 hover:bg-muted">
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">{j.title}</span>
                <span className="block truncate text-sm text-muted-foreground">
                  {j.company} · {j.remote ? t('jobs.remote') : j.location}
                </span>
              </span>
              <span className="text-sm font-semibold text-primary">{j.score}%</span>
              <ChevronRight className="size-4 text-muted-foreground" aria-hidden />
            </Link>
          </li>
        ))}
      </ul>
    )

  return <Card title={t('home.topJobs')}>{body}</Card>
}
