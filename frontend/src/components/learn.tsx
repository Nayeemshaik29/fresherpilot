import { BookOpen, Check, ExternalLink, Flame, FileText, FolderGit2, GraduationCap, PlayCircle, Target } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import type { Resource, ResourceType, Roadmap } from '@/lib/content'
import { type RoadmapProgress, type SkillGap, type Streak, useAddSkill } from '@/lib/learn'

const RESOURCE_ICON: Record<ResourceType, ReactNode> = {
  docs: <BookOpen className="size-4" aria-hidden />,
  video: <PlayCircle className="size-4" aria-hidden />,
  course: <GraduationCap className="size-4" aria-hidden />,
  practice: <Target className="size-4" aria-hidden />,
  article: <FileText className="size-4" aria-hidden />,
  repo: <FolderGit2 className="size-4" aria-hidden />,
}

export function StreakPill({ streak }: { streak: Streak | undefined }) {
  const { t } = useTranslation()
  const n = streak?.current ?? 0
  const lit = Boolean(streak?.activeToday)
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-sm font-semibold ${
        lit ? 'bg-orange-100 text-orange-700 dark:bg-orange-500/15 dark:text-orange-300' : 'bg-muted text-muted-foreground'
      }`}
      aria-label={t('learn.streakLabel', { count: n })}
    >
      <Flame className="size-4" aria-hidden />
      {n}
    </span>
  )
}

export function ProgressBar({ value, label }: { value: number; label: string }) {
  const pct = Math.max(0, Math.min(100, Math.round(value)))
  return (
    <div role="progressbar" aria-label={label} aria-valuenow={pct} aria-valuemin={0} aria-valuemax={100} className="h-2 w-full overflow-hidden rounded-full bg-muted">
      <div className="h-full rounded-full bg-primary transition-[width]" style={{ width: `${pct}%` }} />
    </div>
  )
}

export function ResourceLink({ resource }: { resource: Resource }) {
  const { t } = useTranslation()
  return (
    <a
      href={resource.url}
      target="_blank"
      rel="noopener noreferrer"
      className="flex min-h-12 items-center gap-3 rounded-xl border px-3 py-2 text-sm hover:bg-muted focus-visible:outline-2 focus-visible:outline-ring"
    >
      <span className="text-primary">{RESOURCE_ICON[resource.type]}</span>
      <span className="min-w-0 flex-1">
        <span className="block font-medium">{resource.title}</span>
        <span className="block text-xs text-muted-foreground">{t(`learn.type_${resource.type}`)}</span>
      </span>
      <ExternalLink className="size-4 shrink-0 text-muted-foreground" aria-hidden />
    </a>
  )
}

export function RoadmapCard({ roadmap, progress, recommended, index = 0 }: { roadmap: Roadmap; progress?: RoadmapProgress; recommended?: boolean; index?: number }) {
  const { t } = useTranslation()
  const done = progress?.completedSteps.length ?? 0
  return (
    <Link to={`/learn/${roadmap.id}`} className={`nsb-card nsb-tone nsb-tone-${index % 4} block space-y-2 p-4 focus-visible:outline-2 focus-visible:outline-ring`}>
      <div className="flex items-start justify-between gap-2">
        <h3 className="font-semibold">{roadmap.title}</h3>
        {recommended && (
          <span className="shrink-0 rounded-full bg-primary px-2 py-0.5 text-xs font-medium text-primary-foreground">{t('learn.recommended')}</span>
        )}
      </div>
      <p className="text-sm text-muted-foreground">{roadmap.summary}</p>
      <p className="text-xs text-muted-foreground">
        {t(`learn.level_${roadmap.level}`)} · {t('learn.hours', { count: roadmap.estHours })} · {t('learn.steps', { count: roadmap.steps.length })}
      </p>
      {progress && (
        <div className="space-y-1 pt-1">
          <ProgressBar value={(done / roadmap.steps.length) * 100} label={t('learn.progressOf', { title: roadmap.title })} />
          <p className="text-xs font-medium">{progress.done ? t('learn.completed') : t('learn.stepsDone', { done, total: roadmap.steps.length })}</p>
        </div>
      )}
    </Link>
  )
}

/** One market-demanded skill the user lacks, with a free way to learn it. */
export function GapRow({ gap, roadmap, compact = false }: { gap: SkillGap; roadmap?: Roadmap; compact?: boolean }) {
  const { t } = useTranslation()
  const addSkill = useAddSkill()
  const firstResource = gap.learn.resources[0]
  return (
    <li className="space-y-2 py-3">
      <div className="flex items-baseline justify-between gap-2">
        <span className="font-semibold">{gap.skill}</span>
        <span className="text-sm text-muted-foreground">{t('learn.gapPercent', { percent: gap.percent })}</span>
      </div>
      <ProgressBar value={gap.percent} label={t('learn.gapBar', { skill: gap.skill, percent: gap.percent })} />
      {!compact && (
        <div className="flex flex-wrap gap-2">
          {gap.learn.roadmapId ? (
            // Link works even before the roadmap content chunk has loaded; the title fills in when it does.
            <Button asChild size="sm" variant="secondary">
              <Link to={`/learn/${gap.learn.roadmapId}`}>{roadmap ? t('learn.learnIn', { title: roadmap.title }) : t('learn.startLearning')}</Link>
            </Button>
          ) : (
            firstResource && (
              <Button asChild size="sm" variant="secondary">
                <a href={firstResource.url} target="_blank" rel="noopener noreferrer">
                  {firstResource.title}
                  <ExternalLink aria-hidden />
                </a>
              </Button>
            )
          )}
          <Button size="sm" variant="ghost" disabled={addSkill.isPending || addSkill.isSuccess} onClick={() => addSkill.mutate(gap.skill)}>
            <Check aria-hidden />
            {addSkill.isSuccess ? t('learn.addedSkill') : t('learn.iKnowThis')}
          </Button>
        </div>
      )}
    </li>
  )
}
