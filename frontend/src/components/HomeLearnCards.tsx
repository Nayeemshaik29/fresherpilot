import { ArrowRight, Check } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { useRoadmaps } from '@/lib/content'
import { useProgress, useSetStep, useSkillGaps } from '@/lib/learn'
import { Card, EmptyState } from './Card'
import { GapRow, StreakPill } from './learn'

/** Home: the next step of the user's active roadmap, with a one-tap "Done". */
export function TodayTaskCard({ enabled }: { enabled: boolean }) {
  const { t } = useTranslation()
  const roadmaps = useRoadmaps()
  const progress = useProgress()
  const gaps = useSkillGaps(enabled)
  const setStep = useSetStep()
  const today = progress.data?.today
  const rm = roadmaps.data?.find((r) => r.id === today?.roadmapId)
  const step = rm?.steps.find((s) => s.id === today?.stepId)
  const suggestedId = gaps.data?.gaps.find((g) => g.learn.roadmapId)?.learn.roadmapId
  const suggested = roadmaps.data?.find((r) => r.id === suggestedId)

  let body
  if (!enabled) body = <EmptyState text={t('home.learningEmpty')} />
  else if (rm && step)
    body = (
      <div className="space-y-3">
        <div>
          <p className="font-medium">{step.title}</p>
          <p className="text-sm text-muted-foreground">{rm.title}</p>
        </div>
        <div className="flex gap-2">
          <Button asChild variant="outline" className="flex-1"><Link to={`/learn/${rm.id}`}>{t('learn.open')}</Link></Button>
          <Button className="flex-1" disabled={setStep.isPending} onClick={() => setStep.mutate({ roadmapId: rm.id, stepId: step.id, done: true })}>
            <Check aria-hidden />
            {t('learn.done')}
          </Button>
        </div>
      </div>
    )
  else
    body = (
      <div className="space-y-3">
        <EmptyState text={suggested ? t('learn.suggestStart', { title: suggested.title }) : t('home.learningEmpty')} />
        <Button asChild variant="outline" className="w-full">
          <Link to={suggested ? `/learn/${suggested.id}` : '/learn'}>
            {suggested ? suggested.title : t('learn.browse')}
            <ArrowRight aria-hidden />
          </Link>
        </Button>
      </div>
    )

  return (
    <section className="rounded-2xl border p-4">
      <div className="mb-2 flex items-center justify-between">
        <h2 className="font-semibold">{t('home.learning')}</h2>
        {enabled && <StreakPill streak={progress.data?.streak} />}
      </div>
      {body}
    </section>
  )
}

/** Home: the top 3 skills employers want that the user doesn't have yet. */
export function SkillGapCard({ enabled }: { enabled: boolean }) {
  const { t } = useTranslation()
  const gaps = useSkillGaps(enabled)
  const top = gaps.data?.state === 'READY' ? gaps.data.gaps.slice(0, 3) : []
  return (
    <Card title={t('home.skillGap')}>
      {top.length === 0 ? (
        <EmptyState text={enabled && gaps.data?.state === 'READY' ? t('learn.noGaps') : t('home.skillGapEmpty')} />
      ) : (
        <>
          <p className="text-sm text-muted-foreground">{t('learn.gapHeadline', { skill: top[0].skill, percent: top[0].percent })}</p>
          <ul className="divide-y">
            {top.map((g) => (
              <GapRow key={g.skill} gap={g} compact />
            ))}
          </ul>
          <Button asChild variant="link" className="px-0">
            <Link to="/learn">{t('learn.seePlan')}<ArrowRight aria-hidden /></Link>
          </Button>
        </>
      )}
    </Card>
  )
}
