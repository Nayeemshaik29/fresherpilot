import { ArrowRight, Mic } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { GapRow, RoadmapCard, StreakPill } from '@/components/learn'
import { Button } from '@/components/ui/button'
import { useToken } from '@/lib/auth'
import { useRoadmaps, type Roadmap } from '@/lib/content'
import { progressFor, useProgress, useSkillGaps } from '@/lib/learn'

export function LearnPage() {
  const { t } = useTranslation()
  const token = useToken()
  const roadmaps = useRoadmaps()
  const progress = useProgress()
  const gaps = useSkillGaps()
  const byId = new Map((roadmaps.data ?? []).map((r) => [r.id, r]))
  const gapRoadmaps = new Set((gaps.data?.gaps ?? []).map((g) => g.learn.roadmapId).filter(Boolean))

  const sorted = [...(roadmaps.data ?? [])].sort((a, b) => rank(a) - rank(b))
  function rank(r: Roadmap) {
    if (progressFor(progress.data, r.id) && !progressFor(progress.data, r.id)?.done) return 0
    if (gapRoadmaps.has(r.id)) return 1
    return 2
  }

  const today = progress.data?.today
  const todayRoadmap = today ? byId.get(today.roadmapId) : undefined
  const todayStep = todayRoadmap?.steps.find((s) => s.id === today?.stepId)

  return (
    <div className="space-y-6">
      <header className="flex items-center justify-between gap-2">
        <h1 className="text-3xl font-extrabold tracking-tight">{t('learn.title')}</h1>
        {token && <StreakPill streak={progress.data?.streak} />}
      </header>

      {token && progress.data && (
        <p className="text-sm text-muted-foreground">
          {progress.data.streak.activeToday ? t('learn.streakDone') : progress.data.streak.current > 0 ? t('learn.streakKeep') : t('learn.streakStart')}
        </p>
      )}

      {todayRoadmap && todayStep && (
        <Link to={`/learn/${todayRoadmap.id}`} className="flex items-center gap-3 rounded-2xl bg-primary p-4 text-primary-foreground">
          <span className="min-w-0 flex-1">
            <span className="block text-xs font-medium uppercase opacity-80">{t('learn.continue')}</span>
            <span className="block font-semibold">{todayStep.title}</span>
            <span className="block text-sm opacity-90">{todayRoadmap.title}</span>
          </span>
          <ArrowRight aria-hidden />
        </Link>
      )}

      {token && (
        <Link to="/learn/interview" className="flex items-center gap-3 nsb-card p-4">
          <span className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-teal-deep text-lime dark:bg-secondary" aria-hidden><Mic className="size-5" /></span>
          <span className="min-w-0 flex-1">
            <span className="block font-semibold">{t('interview.title')}</span>
            <span className="block text-sm text-muted-foreground">{t('interview.cardBody')}</span>
          </span>
          <ArrowRight aria-hidden />
        </Link>
      )}

      {token && (
        <section aria-labelledby="gaps-title" className="space-y-2">
          <h2 id="gaps-title" className="text-lg font-semibold">{t('learn.gapsTitle')}</h2>
          {gaps.isLoading && <div className="h-24 animate-pulse rounded-2xl bg-muted" aria-hidden />}
          {gaps.data?.state === 'READY' && (
            <>
              <p className="text-sm text-muted-foreground">{t('learn.gapsSubtitle', { count: gaps.data.matchedJobs })}</p>
              {gaps.data.gaps.length === 0 ? (
                <EmptyState text={t('learn.noGaps')} />
              ) : (
                <ul className="divide-y">
                  {gaps.data.gaps.map((g) => (
                    <GapRow key={g.skill} gap={g} roadmap={g.learn.roadmapId ? byId.get(g.learn.roadmapId) : undefined} />
                  ))}
                </ul>
              )}
            </>
          )}
          {gaps.data && gaps.data.state !== 'READY' && <EmptyState text={t('learn.gapsNotReady')} />}
        </section>
      )}

      {!token && (
        <div className="nsb-card nsb-tone nsb-tone-0 space-y-2 p-4">
          <p className="text-sm">{t('learn.signInToTrack')}</p>
          <Button asChild size="sm"><Link to="/signin">{t('home.signInCta')}</Link></Button>
        </div>
      )}

      <section aria-labelledby="roadmaps-title" className="space-y-3">
        <h2 id="roadmaps-title" className="text-lg font-semibold">{t('learn.roadmaps')}</h2>
        {roadmaps.isLoading && <div className="h-32 animate-pulse rounded-2xl bg-muted" aria-hidden />}
        {sorted.map((r, i) => (
          <RoadmapCard key={r.id} index={i} roadmap={r} progress={progressFor(progress.data, r.id)} recommended={gapRoadmaps.has(r.id)} />
        ))}
      </section>
    </div>
  )
}
