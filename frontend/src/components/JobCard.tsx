import { Bookmark, BookmarkCheck, ChevronDown, ChevronUp, EyeOff, ExternalLink, MapPin, Mic, Sparkles } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import type { JobCard as Job } from '@/lib/api'
import { ScoreRing } from '@/components/ScoreRing'
import { timeAgo, useJobDetail, useSetJobStatus } from '@/lib/jobs'
import { useCreateApplication } from '@/lib/tracker'

const TONES = ['nsb-tone nsb-tone-0', 'nsb-tone nsb-tone-1', 'nsb-tone nsb-tone-2', 'nsb-tone nsb-tone-3']
const TILTS = ['-rotate-[0.6deg]', 'rotate-[0.6deg]', '-rotate-[0.3deg]', 'rotate-[0.4deg]']
const INK = 'border-[#031a19] text-[#06302f]'
const OUTLINE_BTN = 'bg-transparent! text-[#06302f]! hover:bg-[#06302f]/10!'

export function JobCard({ job, index = 0 }: { job: Job; index?: number }) {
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
    <article aria-labelledby={titleId} className={`relative space-y-3 rounded-[1.25rem] border-[3px] p-4 pt-5 shadow-[5px_5px_0_#031a19] transition-transform ${INK} ${TONES[index % TONES.length]} ${open ? '' : TILTS[index % TILTS.length]}`}>
      <span className="nsb-stamp absolute -top-3 right-3 rotate-3 rounded-lg border-[3px] border-[#031a19] bg-pearl px-2.5 py-0.5 font-mono text-xs font-bold text-[#0b5f55]">
        {t('jobs.verified')}
      </span>
      <header className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 id={titleId} className="text-xl leading-tight font-extrabold">{job.title}</h2>
          <p className="font-mono text-xs font-medium tracking-wide uppercase">{job.company}</p>
        </div>
        <ScoreRing onLight score={job.score} label={t('jobs.match', { score: job.score })} />
      </header>

      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm font-medium">
        <span className="inline-flex items-center gap-1">
          <MapPin className="size-3.5" aria-hidden />
          {job.remote ? t('jobs.remote') : job.location || t('jobs.india')}
        </span>
        {job.fresherFriendly && <Badge className="border-2 border-[#031a19] bg-transparent text-[#06302f]">{t('jobs.fresherFriendly')}</Badge>}
        {job.salary && <span>{job.salary}</span>}
        {posted && <span>{posted}</span>}
      </div>

      <p className="flex items-start gap-2 text-sm">
        <Sparkles className="mt-0.5 size-4 shrink-0 text-[#06302f]" aria-hidden />
        <span>{job.reason}</span>
      </p>

      {job.matchedSkills.length > 0 && (
        <SkillList label={t('jobs.youHave')} skills={job.matchedSkills} tone="have" />
      )}
      {job.missingSkills.length > 0 && (
        <SkillList label={t('jobs.toLearn')} skills={job.missingSkills} tone="learn" />
      )}

      {open && (
        <Button asChild variant="outline" className={`w-full ${OUTLINE_BTN}`}><Link to={`/learn/interview?job=${job.id}`}><Mic aria-hidden />{t('interview.practiseJob')}</Link></Button>
      )}
      {open && (
        <div tabIndex={0} role="region" aria-label={t('jobs.details')} className="max-h-80 overflow-y-auto rounded-xl bg-white/70 p-3 text-sm whitespace-pre-line text-[#06302f]" aria-live="polite">
          {detail.isLoading ? t('common.loading') : detail.data?.description || t('jobs.noDescription')}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <Button asChild className="flex-1 bg-[#06302f]! text-pearl! hover:bg-[#06302f]/90!">
          <a href={job.applyUrl} target="_blank" rel="noopener noreferrer" onClick={() => setAskApplied(true)}>
            {t('jobs.apply')}
            <ExternalLink aria-hidden />
          </a>
        </Button>
        <Button
          variant="outline"
          size="icon"
          className={OUTLINE_BTN}
          aria-pressed={saved}
          aria-label={saved ? t('jobs.unsave') : t('jobs.save')}
          onClick={() => setStatus.mutate({ id: job.id, status: saved ? 'NEW' : 'SAVED' })}
        >
          {saved ? <BookmarkCheck /> : <Bookmark />}
        </Button>
        <Button variant="outline" size="icon" className={OUTLINE_BTN} aria-label={t('jobs.hide')} onClick={() => setStatus.mutate({ id: job.id, status: 'HIDDEN' })}>
          <EyeOff />
        </Button>
      </div>

      {askApplied && !track.isSuccess && (
        <div className="flex items-center justify-between gap-2 rounded-xl bg-white/70 p-2 pl-3 text-sm text-[#06302f]">
          <span>{t('jobs.didApply')}</span>
          <Button size="sm" className="bg-[#06302f]! text-pearl!" disabled={track.isPending} onClick={() => track.mutate({ jobId: job.id, stage: 'APPLIED' })}>{t('jobs.trackIt')}</Button>
        </div>
      )}
      {track.isSuccess && <p role="status" className="text-sm font-semibold">{t('jobs.tracked')}</p>}
      <div className="flex items-center justify-between font-mono text-xs">
        <span>{job.sourceLabel}</span>
        <button
          type="button"
          onClick={() => setOpen((o) => !o)}
          aria-expanded={open}
          className="inline-flex min-h-10 items-center gap-1 px-1 font-bold"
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
      <p className="text-xs font-bold">{label}</p>
      <ul className="flex flex-wrap gap-1.5" aria-label={label}>
        {skills.map((s) => (
          <li
            key={s}
            className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
              tone === 'have'
                ? 'border-2 border-[#031a19] bg-white/70'
                : 'border-2 border-dashed border-[#031a19]'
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
    <div className="space-y-3 rounded-2xl border bg-card p-4" aria-hidden>
      <div className="h-5 w-2/3 animate-pulse rounded bg-muted" />
      <div className="h-4 w-1/3 animate-pulse rounded bg-muted" />
      <div className="h-4 w-full animate-pulse rounded bg-muted" />
      <div className="h-12 w-full animate-pulse rounded-lg bg-muted" />
    </div>
  )
}
