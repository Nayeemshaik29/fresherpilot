import { Loader2, RefreshCw } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { JobCard, JobCardSkeleton } from '@/components/JobCard'
import { StaggerItem } from '@/components/StaggerItem'
import { JobsNav } from '@/components/JobsNav'
import { Button } from '@/components/ui/button'
import type { JobFilter } from '@/lib/api'
import { useToken } from '@/lib/auth'
import { errorMessage } from '@/lib/errors'
import { useJobFeed, useRefreshMatches } from '@/lib/jobs'

const FILTERS: JobFilter[] = ['all', 'saved', 'remote', 'cities']

function Hero() {
  const { t } = useTranslation()
  return (
    <div className="space-y-2">
      <h1 className="text-4xl leading-[0.95] font-extrabold tracking-tight">
        {t('jobs.heroLead')} <span className="font-serif font-normal text-primary italic dark:text-lime">{t('jobs.heroMinus')}</span> {t('jobs.heroTail')}
      </h1>
      <p className="text-sm text-muted-foreground">{t('jobs.heroSub')}</p>
    </div>
  )
}

export function JobsPage() {
  const { t } = useTranslation()
  const token = useToken()
  const [filter, setFilter] = useState<JobFilter>('all')

  if (!token) {
    return (
      <div className="space-y-4">
          <Hero />
        <div aria-hidden className="relative -rotate-1 rounded-[1.25rem] border-[3px] border-[#031a19] bg-lime p-4 pt-5 text-[#06302f] shadow-[5px_5px_0_#031a19] select-none">
          <span className="absolute -top-3 right-3 rotate-3 rounded-lg border-[3px] border-[#031a19] bg-pearl px-2.5 py-0.5 font-mono text-xs font-bold text-[#0b5f55]">{t('jobs.sample')}</span>
          <p className="font-mono text-xs font-medium uppercase">Northwind Labs</p>
          <p className="text-xl font-extrabold">Junior Java Developer</p>
          <p className="mt-1 text-sm font-medium">{t('jobs.sampleNote')}</p>
        </div>
        <EmptyState text={t('jobs.signedOut')} />
        <Button asChild className="w-full"><Link to="/signin">{t('home.signInCta')}</Link></Button>
      </div>
    )
  }

  return (
    <div className="space-y-4">
      <header className="flex flex-wrap items-start justify-between gap-2">
        <Hero />
        <RefreshButton />
      </header>
      <JobsNav />
      <div role="tablist" aria-label={t('jobs.filters')} className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
        {FILTERS.map((f) => (
          <button
            key={f}
            role="tab"
            aria-selected={filter === f}
            onClick={() => setFilter(f)}
            className={`min-h-10 shrink-0 rounded-full border-2 px-4 text-sm font-bold ${
              filter === f ? 'border-[#031a19] bg-lime text-[#06302f] shadow-[2px_2px_0_#031a19]' : 'border-input'
            }`}
          >
            {t(`jobs.filter_${f}`)}
          </button>
        ))}
      </div>
      <Feed key={filter} filter={filter} />
    </div>
  )
}

function Feed({ filter }: { filter: JobFilter }) {
  const { t } = useTranslation()
  const feed = useJobFeed(filter)
  const first = feed.data?.pages[0]
  const items = feed.data?.pages.flatMap((p) => p.items) ?? []

  if (feed.isLoading) {
    return (
      <div className="space-y-3" role="status" aria-label={t('common.loading')}>
        <JobCardSkeleton />
        <JobCardSkeleton />
      </div>
    )
  }
  if (feed.isError) return <p role="alert" className="text-destructive">{errorMessage(t, feed.error)}</p>

  if (first?.state === 'NO_PROFILE') {
    return (
      <div className="space-y-3">
        <EmptyState text={t('jobs.needProfile')} />
        <Button asChild className="w-full"><Link to="/onboarding">{t('home.finishCta')}</Link></Button>
      </div>
    )
  }

  return (
    <div className="space-y-3">
      {first?.state === 'MATCHING' && (
        <p role="status" className="flex items-center gap-2 rounded-xl bg-secondary p-3 text-sm text-secondary-foreground">
          <Loader2 className="size-4 animate-spin" aria-hidden />
          {t('jobs.matching')}
        </p>
      )}
      {items.length === 0 && first?.state === 'READY' && <EmptyState text={t(`jobs.empty_${filter}`)} />}
      {items.map((job, i) => (
        <StaggerItem key={job.id} index={i}><JobCard job={job} index={i} /></StaggerItem>
      ))}
      {feed.hasNextPage && (
        <Button variant="outline" className="w-full" disabled={feed.isFetchingNextPage} onClick={() => feed.fetchNextPage()}>
          {feed.isFetchingNextPage ? t('common.loading') : t('jobs.loadMore')}
        </Button>
      )}
    </div>
  )
}

function RefreshButton() {
  const { t } = useTranslation()
  const refresh = useRefreshMatches()
  return (
    <Button variant="ghost" size="sm" onClick={() => refresh.mutate()} disabled={refresh.isPending}>
      <RefreshCw className={refresh.isPending ? 'animate-spin' : ''} aria-hidden />
      {t('jobs.refresh')}
    </Button>
  )
}
