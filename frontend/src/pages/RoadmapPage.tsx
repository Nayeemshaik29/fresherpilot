import { ArrowLeft, Check, PartyPopper } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router-dom'
import { ProgressBar, ResourceLink, StreakPill } from '@/components/learn'
import { Button } from '@/components/ui/button'
import { useToken } from '@/lib/auth'
import { useRoadmap } from '@/lib/content'
import { errorMessage } from '@/lib/errors'
import { progressFor, useAddSkill, useProgress, useSetStep, useStartRoadmap } from '@/lib/learn'
import { useProfile } from '@/lib/queries'

export function RoadmapPage() {
  const { t } = useTranslation()
  const { id } = useParams()
  const token = useToken()
  const roadmap = useRoadmap(id)
  const progress = useProgress()
  const start = useStartRoadmap()
  const setStep = useSetStep()
  const mine = progressFor(progress.data, id ?? '')

  if (roadmap.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-muted" aria-hidden />
  const rm = roadmap.data
  if (!rm) {
    return (
      <div className="space-y-3">
        <p>{t('learn.notFound')}</p>
        <Button asChild variant="outline"><Link to="/learn">{t('learn.back')}</Link></Button>
      </div>
    )
  }
  const done = new Set(mine?.completedSteps ?? [])
  const nextId = rm.steps.find((s) => !done.has(s.id))?.id

  return (
    <div className="space-y-5">
      <Link to="/learn" className="inline-flex min-h-10 items-center gap-1 text-sm text-muted-foreground">
        <ArrowLeft className="size-4" aria-hidden />
        {t('learn.back')}
      </Link>
      <header className="space-y-2">
        <div className="flex items-start justify-between gap-2">
          <h1 className="text-3xl font-extrabold tracking-tight">{rm.title}</h1>
          {token && <StreakPill streak={progress.data?.streak} />}
        </div>
        <p className="text-muted-foreground">{rm.summary}</p>
        <p className="text-sm text-muted-foreground">
          {t(`learn.level_${rm.level}`)} · {t('learn.hours', { count: rm.estHours })} · {rm.skills.join(', ')}
        </p>
        {mine && <ProgressBar value={(done.size / rm.steps.length) * 100} label={t('learn.progressOf', { title: rm.title })} />}
      </header>

      {token && !mine && (
        <Button size="lg" className="w-full" disabled={start.isPending} onClick={() => start.mutate(rm.id)}>
          {t('learn.start')}
        </Button>
      )}
      {!token && <p className="rounded-xl bg-muted p-3 text-sm">{t('learn.signInToTrack')}</p>}
      {(setStep.isError || start.isError) && (
        <p role="alert" className="text-sm text-destructive">{errorMessage(t, setStep.error ?? start.error)}</p>
      )}

      {mine?.done && <Completed skills={rm.skills} />}

      <ol className="space-y-3">
        {rm.steps.map((step, i) => {
          const isDone = done.has(step.id)
          return (
            <li key={step.id} className={`space-y-3 nsb-card p-4 ${step.id === nextId && mine ? 'border-primary' : ''}`}>
              <div className="flex items-start gap-3">
                <button
                  type="button"
                  role="checkbox"
                  aria-checked={isDone}
                  aria-label={t('learn.markDone', { title: step.title })}
                  disabled={!token || setStep.isPending}
                  onClick={() => setStep.mutate({ roadmapId: rm.id, stepId: step.id, done: !isDone })}
                  className={`flex size-12 shrink-0 items-center justify-center rounded-full border-2 text-sm font-semibold focus-visible:outline-2 focus-visible:outline-ring disabled:opacity-60 ${
                    isDone ? 'border-primary bg-primary text-primary-foreground' : 'border-input'
                  }`}
                >
                  {isDone ? <Check className="size-5" aria-hidden /> : i + 1}
                </button>
                <div className="min-w-0 pt-1">
                  <h2 className={`font-semibold ${isDone ? 'text-muted-foreground line-through' : ''}`}>{step.title}</h2>
                  <p className="text-sm text-muted-foreground">{step.description}</p>
                </div>
              </div>
              <ul className="space-y-2" aria-label={t('learn.resourcesFor', { title: step.title })}>
                {step.resources.map((r) => (
                  <li key={r.url + r.title}><ResourceLink resource={r} /></li>
                ))}
              </ul>
            </li>
          )
        })}
      </ol>
    </div>
  )
}

/** After the last step: offer to add the roadmap's skills to the profile (which re-runs job matching). */
function Completed({ skills }: { skills: string[] }) {
  const { t } = useTranslation()
  const profile = useProfile()
  const addSkill = useAddSkill()
  const have = new Set((profile.data?.profile.skills ?? []).map((s) => s.toLowerCase()))
  const missing = skills.filter((s) => !have.has(s.toLowerCase()))
  return (
    <section className="space-y-3 rounded-2xl bg-secondary p-4 text-secondary-foreground">
      <p className="flex items-center gap-2 font-semibold">
        <PartyPopper className="size-5" aria-hidden />
        {t('learn.completedTitle')}
      </p>
      {missing.length > 0 ? (
        <>
          <p className="text-sm">{t('learn.addSkillsPrompt')}</p>
          <div className="flex flex-wrap gap-2">
            {missing.map((s) => (
              <Button key={s} size="sm" variant="outline" disabled={addSkill.isPending} onClick={() => addSkill.mutate(s)}>
                + {s}
              </Button>
            ))}
          </div>
        </>
      ) : (
        <p className="text-sm">{t('learn.skillsOnProfile')}</p>
      )}
    </section>
  )
}
