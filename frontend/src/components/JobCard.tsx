import { Bookmark, BookmarkCheck, ChevronDown, ChevronUp, EyeOff, ExternalLink, MapPin, Sparkles } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import type { JobCard as Job } from '@/lib/api'
import { timeAgo, useJobDetail, useSetJobStatus } from '@/lib/jobs'
import { useCreateApplication } from '@/lib/tracker'

function scoreTone(score: number) {
  if (score >= 70) return 'bg-emerald-100 text-emerald-800 dark:bg-emerald-500/15 dark:text-emerald-300'
  if (score >= 45) return 'bg-amber-100 text-amber-800 dark:bg-amber-500/15 dark:text-amber-300'
  return 'bg-muted text-muted-foreground'
}

export function JobCard({ job }: { job: Job }) {
  const { t, i18n } = useTranslation()
  const [open, setOpen] = useState(false)
  const detail = useJobDetail(job.id, open)
  const setStatus = useSetJobStatus()
  const track = useCreateApplication()
  const [askApplied, setAskApplied] = useState(false)
  const saved = job.status === 'SAVED'
  const posted = timeAgo(job.postedAt, i18n.language)
  const titleId = `job-${job.id}-title`

  return (
    <article aria-labelledby={titleId} className="space-y-3 rounded-2xl border p-4">
      <header className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 id={titleId} className="font-semibold leading-snug">{job.title}</h2>
          <p className="text-sm text-muted-foreground">{job.company}</p>
        </div>
        <span className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold ${scoreTone(job.score)}`}>
          {t('jobs.match', { score: job.score })}
        </span>
      </header>

      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted-foreground">
        <span className="inline-flex items-center gap-1">
          <MapPin className="size-3.5" aria-hidden />
          {job.remote ? t('jobs.remote') : job.location || t('jobs.india')}
        </span>
        {job.fresherFriendly && <Badge variant="secondary">{t('jobs.fresherFriendly')}</Badge>}
        {job.salary && <span>{job.salary}</span>}
        {posted && <span>{posted}</span>}
      </div>

      <p className="flex items-start gap-2 text-sm">
        <Sparkles className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
        <span>{job.reason}</span>
      </p>

      {job.matchedSkills.length > 0 && (
        <SkillList label={t('jobs.youHave')} skills={job.matchedSkills} tone="have" />
      )}
      {job.missingSkills.length > 0 && (
        <SkillList label={t('jobs.toLearn')} skills={job.missingSkills} tone="learn" />
      )}

      {open && (
        <div className="max-h-80 overflow-y-auto rounded-xl bg-muted p-3 text-sm whitespace-pre-line" aria-live="polite">
          {detail.isLoading ? t('common.loading') : detail.data?.description || t('jobs.noDescription')}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <Button asChild className="flex-1">
          <a href={job.applyUrl} target="_blank" rel="noopener noreferrer" onClick={() => setAskApplied(true)}>
            {t('jobs.apply')}
            <ExternalLink aria-hidden />
          </a>
        </Button>
        <Button
          variant="outline"
          size="icon"
          aria-pressed={saved}
          aria-label={saved ? t('jobs.unsave') : t('jobs.save')}
          onClick={() => setStatus.mutate({ id: job.id, status: saved ? 'NEW' : 'SAVED' })}
        >
          {saved ? <BookmarkCheck className="text-primary" /> : <Bookmark />}
        </Button>
        <Button variant="outline" size="icon" aria-label={t('jobs.hide')} onClick={() => setStatus.mutate({ id: job.id, status: 'HIDDEN' })}>
          <EyeOff />
        </Button>
      </div>

      {askApplied && !track.isSuccess && (
        <div className="flex items-center justify-between gap-2 rounded-xl bg-secondary p-2 pl-3 text-sm text-secondary-foreground">
          <span>{t('jobs.didApply')}</span>
          <Button size="sm" disabled={track.isPending} onClick={() => track.mutate({ jobId: job.id, stage: 'APPLIED' })}>{t('jobs.trackIt')}</Button>
        </div>
      )}
      {track.isSuccess && <p role="status" className="text-sm text-primary">{t('jobs.tracked')}</p>}
      <div className="flex items-center justify-between text-xs text-muted-foreground">
        <span>{job.sourceLabel}</span>
        <button
          type="button"
          onClick={() => setOpen((o) => !o)}
          aria-expanded={open}
          className="inline-flex min-h-10 items-center gap-1 px-1 font-medium text-foreground"
        >
          {open ? t('jobs.lessDetails') : t('jobs.details')}
          {open ? <ChevronUp className="size-4" aria-hidden /> : <ChevronDown className="size-4" aria-hidden />}
        </button>
      </div>
    </article>
  )
}

function SkillList({ label, skills, tone }: { label: string; skills: string[]; tone: 'have' | 'learn' }) {
  return (
    <div className="space-y-1.5">
      <p className="text-xs font-medium text-muted-foreground">{label}</p>
      <ul className="flex flex-wrap gap-1.5" aria-label={label}>
        {skills.map((s) => (
          <li
            key={s}
            className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
              tone === 'have'
                ? 'bg-emerald-50 text-emerald-800 dark:bg-emerald-500/10 dark:text-emerald-300'
                : 'border border-dashed border-amber-400 text-amber-800 dark:text-amber-300'
            }`}
          >
            {s}
          </li>
        ))}
      </ul>
    </div>
  )
}

export function JobCardSkeleton() {
  return (
    <div className="space-y-3 rounded-2xl border p-4" aria-hidden>
      <div className="h-5 w-2/3 animate-pulse rounded bg-muted" />
      <div className="h-4 w-1/3 animate-pulse rounded bg-muted" />
      <div className="h-4 w-full animate-pulse rounded bg-muted" />
      <div className="h-12 w-full animate-pulse rounded-lg bg-muted" />
    </div>
  )
}
