import { ChevronLeft, ChevronRight, ExternalLink, Mail, Mic, Plus, Trash2 } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { JobsNav } from '@/components/JobsNav'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { useToken } from '@/lib/auth'
import { errorMessage } from '@/lib/errors'
import { timeAgo } from '@/lib/jobs'
import {
  type Application, STAGES, type Stage, useApplicationEvents, useApplications, useCreateApplication, useDeleteApplication, useUpdateApplication,
} from '@/lib/tracker'

/** Pipeline order for the ←/→ buttons (REJECTED sits outside the happy path). */
const FLOW: Stage[] = ['SAVED', 'APPLIED', 'ASSESSMENT', 'INTERVIEW', 'OFFER']

export function TrackerPage() {
  const { t } = useTranslation()
  const token = useToken()
  const apps = useApplications()
  const [adding, setAdding] = useState(false)

  if (!token) {
    return (
      <div className="space-y-4">
        <JobsNav />
        <EmptyState text={t('jobs.signedOut')} />
      </div>
    )
  }
  const byStage = (s: Stage) => (apps.data ?? []).filter((a) => a.stage === s)

  return (
    <div className="space-y-4">
      <JobsNav />
      <div className="flex items-center justify-between gap-3">
        <p className="text-sm text-muted-foreground">{t('tracker.hint')}</p>
        <Button size="sm" variant="secondary" onClick={() => setAdding((v) => !v)} aria-expanded={adding}>
          <Plus aria-hidden />
          {t('tracker.add')}
        </Button>
      </div>
      {adding && <AddForm onDone={() => setAdding(false)} />}
      {apps.isLoading && <div className="h-40 animate-pulse rounded-2xl bg-muted" aria-hidden />}
      {apps.data && apps.data.length === 0 && !adding && <EmptyState text={t('tracker.empty')} />}
      {apps.data && apps.data.length > 0 && (
        <div className="relative -mx-4 flex snap-x snap-mandatory gap-3 overflow-x-auto px-4 pb-2" aria-label={t('tracker.board')}>
          {STAGES.map((stage) => (
            <section key={stage} aria-labelledby={`col-${stage}`} className="relative w-[82%] max-w-80 shrink-0 snap-start space-y-2 rounded-2xl bg-muted/60 p-3">
              <h2 id={`col-${stage}`} className="flex items-center justify-between text-sm font-semibold">
                {t(`tracker.stage_${stage}`)}
                <span className="rounded-full bg-background px-2 text-xs">{byStage(stage).length}</span>
              </h2>
              <ul className="space-y-2">
                {byStage(stage).map((a) => <AppCard key={a.id} app={a} />)}
              </ul>
            </section>
          ))}
        </div>
      )}
    </div>
  )
}

function AppCard({ app }: { app: Application }) {
  const { t, i18n } = useTranslation()
  const update = useUpdateApplication()
  const remove = useDeleteApplication()
  const [open, setOpen] = useState(false)
  const [notes, setNotes] = useState(app.notes ?? '')
  const events = useApplicationEvents(app.id, open)
  const i = FLOW.indexOf(app.stage)
  const prev = i > 0 ? FLOW[i - 1] : null
  const next = i >= 0 && i < FLOW.length - 1 ? FLOW[i + 1] : null
  const move = (stage: Stage) => update.mutate({ id: app.id, stage })

  return (
    <li className="space-y-2 rounded-xl border bg-background p-3">
      <button type="button" className="block w-full text-left" onClick={() => setOpen((o) => !o)} aria-expanded={open}>
        <span className="block font-semibold leading-snug">{app.role}</span>
        <span className="block text-sm text-muted-foreground">{app.company}</span>
        <span className="mt-1 flex items-center gap-2 text-xs text-muted-foreground">
          {app.source === 'EMAIL' && <span className="inline-flex items-center gap-1"><Mail className="size-3" aria-hidden />{t('tracker.fromEmail')}</span>}
          {t('tracker.since', { when: timeAgo(app.stageChangedAt, i18n.language) })}
        </span>
      </button>
      <div className="flex items-center gap-1">
        <Button size="icon-sm" variant="ghost" disabled={!prev || update.isPending} onClick={() => prev && move(prev)}
          aria-label={prev ? t('tracker.moveTo', { stage: t(`tracker.stage_${prev}`) }) : t('tracker.noPrev')}>
          <ChevronLeft />
        </Button>
        <label className="sr-only" htmlFor={`stage-${app.id}`}>{t('tracker.stageLabel')}</label>
        <select
          id={`stage-${app.id}`}
          value={app.stage}
          onChange={(e) => move(e.target.value as Stage)}
          className="h-10 min-w-0 flex-1 rounded-lg border border-input bg-background px-2 text-sm"
        >
          {STAGES.map((s) => <option key={s} value={s}>{t(`tracker.stage_${s}`)}</option>)}
        </select>
        <Button size="icon-sm" variant="ghost" disabled={!next || update.isPending} onClick={() => next && move(next)}
          aria-label={next ? t('tracker.moveTo', { stage: t(`tracker.stage_${next}`) }) : t('tracker.noNext')}>
          <ChevronRight />
        </Button>
      </div>
      {(app.stage === 'INTERVIEW' || app.stage === 'ASSESSMENT') && (
        <Button asChild size="sm" variant="secondary" className="w-full"><Link to={app.jobId ? `/learn/interview?job=${app.jobId}` : '/learn/interview'}><Mic aria-hidden />{t('interview.title')}</Link></Button>
      )}
      {open && (
        <div className="space-y-3 border-t pt-2">
          {app.applyUrl && (
            <a href={app.applyUrl} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center gap-1 text-sm text-primary">
              {t('tracker.openPosting')} <ExternalLink className="size-3.5" aria-hidden />
            </a>
          )}
          <div className="space-y-1">
            <Label htmlFor={`notes-${app.id}`}>{t('tracker.notes')}</Label>
            <Textarea id={`notes-${app.id}`} rows={3} maxLength={2000} value={notes} onChange={(e) => setNotes(e.target.value)}
              onBlur={() => notes !== (app.notes ?? '') && update.mutate({ id: app.id, notes })} placeholder={t('tracker.notesHint')} />
          </div>
          {events.data && (
            <ol className="space-y-1 text-xs text-muted-foreground" aria-label={t('tracker.timeline')}>
              {events.data.map((e, k) => (
                <li key={k}>
                  {timeAgo(e.createdAt, i18n.language)}: {t(`tracker.stage_${e.toStage}`)}
                  {e.cause === 'email' && e.emailId ? (
                    <> · <Link className="underline" to={`/inbox/${e.emailId}`}>{t('tracker.viaEmail', { subject: e.emailSubject ?? '' })}</Link></>
                  ) : null}
                </li>
              ))}
            </ol>
          )}
          <Button size="sm" variant="ghost" className="text-destructive" disabled={remove.isPending}
            onClick={() => window.confirm(t('tracker.deleteConfirm')) && remove.mutate(app.id)}>
            <Trash2 aria-hidden />
            {t('tracker.delete')}
          </Button>
        </div>
      )}
    </li>
  )
}

function AddForm({ onDone }: { onDone: () => void }) {
  const { t } = useTranslation()
  const create = useCreateApplication()
  const [company, setCompany] = useState('')
  const [role, setRole] = useState('')
  const [url, setUrl] = useState('')
  const submit = (e: FormEvent) => {
    e.preventDefault()
    create.mutate({ company, role, applyUrl: url || undefined, stage: 'APPLIED' }, { onSuccess: onDone })
  }
  return (
    <form onSubmit={submit} className="space-y-3 rounded-2xl border p-4" aria-label={t('tracker.add')}>
      <div className="space-y-1.5">
        <Label htmlFor="add-company">{t('tracker.company')}</Label>
        <Input id="add-company" required maxLength={200} value={company} onChange={(e) => setCompany(e.target.value)} />
      </div>
      <div className="space-y-1.5">
        <Label htmlFor="add-role">{t('tracker.role')}</Label>
        <Input id="add-role" required maxLength={200} value={role} onChange={(e) => setRole(e.target.value)} />
      </div>
      <div className="space-y-1.5">
        <Label htmlFor="add-url">{t('tracker.link')}</Label>
        <Input id="add-url" type="url" inputMode="url" maxLength={1000} placeholder="https://" value={url} onChange={(e) => setUrl(e.target.value)} />
      </div>
      {create.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, create.error)}</p>}
      <Button type="submit" className="w-full" disabled={create.isPending}>{t('tracker.addCta')}</Button>
    </form>
  )
}
