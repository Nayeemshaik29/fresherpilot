import { ArrowLeft, ArrowRight, Check, Circle, Mic, MicOff, RotateCcw, Sparkles, Volume2 } from 'lucide-react'
import { m } from 'motion/react'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { errorMessage } from '@/lib/errors'
import { type Interview, type InterviewQuestion, useAnswer, useFinishInterview, useInterview } from '@/lib/interview'
import { readAloud, stopReading, useDictation } from '@/lib/speech'

export function InterviewPage() {
  const { t } = useTranslation()
  const { id = '' } = useParams()
  const interview = useInterview(id)
  const d = interview.data
  return (
    <div className="space-y-4">
      <Link to="/learn/interview" className="inline-flex min-h-11 items-center gap-1 text-sm font-medium"><ArrowLeft className="size-4" aria-hidden />{t('interview.title')}</Link>
      {interview.isLoading && <div className="h-64 animate-pulse rounded-2xl bg-muted" role="status" aria-label={t('common.loading')} />}
      {interview.isError && <p role="alert" className="text-destructive">{errorMessage(t, interview.error)}</p>}
      {d && (d.finished ? <Result d={d} /> : <Session d={d} />)}
    </div>
  )
}

function Session({ d }: { d: Interview }) {
  const { t } = useTranslation()
  const finish = useFinishInterview(String(d.id))
  const [at, setAt] = useState(() => Math.max(0, d.questions.findIndex((q) => !q.answer)))
  const q = d.questions[at]
  const last = at === d.questions.length - 1
  const answered = d.questions.filter((x) => x.answer).length
  // Braces matter: scrollTo returns a promise in newer Chrome, and React would call it as a clean-up.
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [at])

  return (
    <div className="space-y-5">
      <div className="space-y-2">
        <p className="text-sm font-medium text-muted-foreground">{t('interview.progress', { n: at + 1, total: d.questions.length })}{d.role && ` · ${d.role}`}</p>
        <div className="flex gap-1" aria-hidden>
          {d.questions.map((x, i) => (
            <span key={x.position} className={`h-1.5 flex-1 rounded-full ${i === at ? 'bg-primary' : x.answer ? 'bg-ring/70' : 'bg-muted-foreground/25'}`} />
          ))}
        </div>
      </div>

      <m.div key={q.position} initial={{ opacity: 0, x: 24 }} animate={{ opacity: 1, x: 0 }} transition={{ duration: 0.25, ease: 'easeOut' }}>
        <Question interviewId={String(d.id)} q={q} />
      </m.div>

      <div className="flex flex-wrap gap-2">
        {at > 0 && <Button variant="outline" onClick={() => setAt(at - 1)}>{t('interview.previous')}</Button>}
        {!last && <Button variant={q.answer ? 'default' : 'outline'} className="flex-1" onClick={() => setAt(at + 1)}>{q.answer ? t('interview.next') : t('interview.skip')}<ArrowRight aria-hidden /></Button>}
        {last && <Button className="flex-1" disabled={answered === 0 || finish.isPending} onClick={() => finish.mutate()}>{finish.isPending ? t('interview.reviewing') : t('interview.finish')}</Button>}
      </div>
      {!last && answered > 0 && <Button variant="ghost" className="w-full" disabled={finish.isPending} onClick={() => finish.mutate()}>{t('interview.finishEarly')}</Button>}
      {finish.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, finish.error)}</p>}
    </div>
  )
}

const VOICE_OK = 'nsb-voice-ok'
const draftKey = (id: string, position: number) => `nsb-interview-${id}-${position}`
const stored = {
  get: (s: () => Storage, k: string) => { try { return s().getItem(k) } catch { return null } },
  set: (s: () => Storage, k: string, v: string) => { try { if (v) s().setItem(k, v); else s().removeItem(k) } catch { /* private mode */ } },
}
const session = () => sessionStorage
const local = () => localStorage

function Question({ interviewId, q }: { interviewId: string; q: InterviewQuestion }) {
  const { t } = useTranslation()
  const save = useAnswer(interviewId)
  const key = draftKey(interviewId, q.position)
  const [text, setTextState] = useState(() => stored.get(session, key) ?? q.answer ?? '')
  const [editing, setEditing] = useState(!q.feedback)
  const [askVoice, setAskVoice] = useState(false)
  const setText = (v: string) => {
    const cut = v.slice(0, 4000)
    stored.set(session, key, cut)
    setTextState(cut)
  }
  const voice = useDictation((phrase) => setText(`${text.trimEnd()}${text.trim() ? ' ' : ''}${phrase}`))
  useEffect(() => stopReading, [])

  const toggleVoice = () => {
    if (voice.listening) return voice.stop()
    stopReading()
    if (stored.get(local, VOICE_OK)) return voice.start()
    setAskVoice(true)
  }
  const check = () => {
    voice.stop()
    save.mutate({ position: q.position, answer: text.trim() }, {
      onSuccess: () => {
        stored.set(session, key, '')
        setEditing(false)
      },
    })
  }

  return (
    <div className="space-y-4">
      <section className="space-y-3 rounded-2xl bg-teal-deep p-5 text-pearl dark:border">
        <p className="text-sm font-semibold text-lime">{q.topic && q.kind === 'TECHNICAL' ? q.topic : t(`interview.kind_${q.kind}`)}</p>
        <h1 className="text-xl leading-snug font-bold">{q.question}</h1>
        {q.tip && <p className="text-sm text-pearl/85">{q.tip}</p>}
        {'speechSynthesis' in window && (
          <button type="button" onClick={() => readAloud(q.question)} className="inline-flex min-h-11 items-center gap-2 text-sm font-medium underline"><Volume2 className="size-4" aria-hidden />{t('interview.listen')}</button>
        )}
      </section>

      {editing || !q.feedback ? (
        <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); check() }}>
          <Label htmlFor="answer">{t('interview.yourAnswer')}</Label>
          <Textarea id="answer" rows={7} maxLength={4000} value={text} onChange={(e) => setText(e.target.value)} placeholder={t('interview.placeholder')} className="min-h-44 bg-card" />
          {voice.interim && <p className="text-sm text-muted-foreground italic">{voice.interim}</p>}
          {askVoice && (
            <div className="space-y-3 rounded-xl bg-secondary p-4 text-sm text-secondary-foreground">
              <p>{t('interview.voiceNotice')}</p>
              <div className="flex gap-2">
                <Button type="button" size="sm" onClick={() => { stored.set(local, VOICE_OK, '1'); setAskVoice(false); voice.start() }}>{t('interview.voiceUse')}</Button>
                <Button type="button" size="sm" variant="ghost" onClick={() => setAskVoice(false)}>{t('interview.voiceType')}</Button>
              </div>
            </div>
          )}
          <div className="flex flex-wrap gap-2">
            {voice.supported && (
              <Button type="button" variant={voice.listening ? 'secondary' : 'outline'} aria-pressed={voice.listening} onClick={toggleVoice}>
                {voice.listening ? (
                  <m.span className="flex" animate={{ scale: [1, 1.25, 1] }} transition={{ duration: 1.1, repeat: Infinity }}><MicOff aria-hidden /></m.span>
                ) : <Mic aria-hidden />}
                {voice.listening ? t('interview.stop') : t('interview.speak')}
              </Button>
            )}
            <Button type="submit" className="flex-[1_1_9rem]" disabled={!text.trim() || save.isPending}>{t('interview.check')}</Button>
          </div>
          <p role="status" className="text-sm text-muted-foreground">{voice.listening ? t('interview.listening') : !voice.supported && t('interview.noVoice')}</p>
          {voice.problem && <p role="alert" className="text-sm text-destructive">{t(`interview.voice_${voice.problem}`)}</p>}
          {save.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, save.error)}</p>}
        </form>
      ) : (
        <Feedback q={q} onRetry={() => { setText(q.answer ?? ''); setEditing(true) }} />
      )}
    </div>
  )
}

function Feedback({ q, onRetry }: { q: InterviewQuestion; onRetry?: () => void }) {
  const { t } = useTranslation()
  const f = q.feedback!
  const hits = f.points.filter((p) => p.hit).length
  const tooShort = f.words < 25 && hits < f.points.length
  return (
    <div className="space-y-4">
      <section aria-live="polite" className="space-y-3 rounded-2xl border bg-card p-4">
        <h2 className="font-semibold">{t('interview.mentioned', { hits, total: f.points.length })}</h2>
        <ul className="space-y-2">
          {f.points.map((p, i) => (
            <m.li key={p.label} initial={{ opacity: 0, x: -10 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: i * 0.12, duration: 0.25 }} className={`flex items-start gap-2 ${p.hit ? '' : 'text-muted-foreground'}`}>
              {p.hit ? <span className="mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-full bg-lime text-teal-deep"><Check className="size-3.5" aria-hidden /></span> : <Circle className="mt-0.5 size-5 shrink-0" aria-hidden />}
              <span><span className="sr-only">{t(p.hit ? 'interview.hit' : 'interview.miss')} </span>{p.label}</span>
            </m.li>
          ))}
        </ul>
        {tooShort && <p className="text-sm">{t('interview.short', { count: f.words })}</p>}
        {f.words > 220 && <p className="text-sm">{t('interview.long', { count: f.words })}</p>}
        <p className="text-sm text-muted-foreground">{t('interview.checkNote')}{f.sample && ` ${t('interview.compare')}`}</p>
      </section>
      <details className="rounded-2xl border bg-card p-4">
        <summary className="min-h-11 cursor-pointer content-center font-medium">{t('interview.yourAnswer')}</summary>
        <p className="mt-2 text-sm whitespace-pre-line">{q.answer}</p>
      </details>
      {f.sample && (
        <details className="rounded-2xl border bg-card p-4">
          <summary className="min-h-11 cursor-pointer content-center font-medium">{t('interview.sample')}</summary>
          <p className="mt-2 text-sm">{f.sample}</p>
        </details>
      )}
      {onRetry && <Button variant="outline" className="w-full" onClick={onRetry}><RotateCcw aria-hidden />{t('interview.retry')}</Button>}
    </div>
  )
}

function Result({ d }: { d: Interview }) {
  const { t } = useTranslation()
  const r = d.review!
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [])
  return (
    <div className="space-y-6">
      <section className="space-y-2 rounded-2xl bg-teal-deep p-5 text-pearl dark:border">
        <h1 className="text-2xl font-bold">{t('interview.done')}</h1>
        <p>{t('interview.doneBody', { answered: r.answered, questions: d.questions.length, covered: r.covered, total: r.total })}</p>
        <div className="h-3 overflow-hidden rounded-full bg-pearl/20" aria-hidden>
          <m.div className="h-full origin-left rounded-full bg-lime" initial={{ scaleX: 0 }} animate={{ scaleX: r.total ? r.covered / r.total : 0 }} transition={{ duration: 0.9, ease: 'easeOut', delay: 0.2 }} />
        </div>
      </section>

      {r.ai && (
        <section aria-labelledby="ai" className="space-y-3 rounded-2xl border bg-card p-4">
          <h2 id="ai" className="flex items-center gap-2 font-semibold"><Sparkles className="size-4" aria-hidden />{t('interview.aiTitle')}</h2>
          <p>{r.ai.summary}</p>
          {r.ai.strengths.length > 0 && <List title={t('interview.aiGood')} items={r.ai.strengths} />}
          {r.ai.improvements.length > 0 && <List title={t('interview.aiImprove')} items={r.ai.improvements} />}
          <p className="text-sm text-muted-foreground">{t('interview.aiNote')}</p>
        </section>
      )}

      {r.revise.length > 0 && (
        <section aria-labelledby="revise" className="space-y-2">
          <h2 id="revise" className="text-lg font-semibold">{t('interview.revise')}</h2>
          <ul className="space-y-2">
            {r.revise.map(({ topic, learn }) => {
              const cls = 'flex min-h-14 items-center justify-between gap-2 rounded-2xl border bg-card px-4 font-medium hover:bg-secondary'
              return (
                <li key={topic}>
                  {learn.roadmapId
                    ? <Link to={`/learn/${learn.roadmapId}`} className={cls}>{topic}<ArrowRight className="size-4" aria-hidden /></Link>
                    : <a href={learn.resources[0]?.url} target="_blank" rel="noopener noreferrer" className={cls}>{topic}<ArrowRight className="size-4" aria-hidden /></a>}
                </li>
              )
            })}
          </ul>
        </section>
      )}

      <section aria-labelledby="all" className="space-y-2">
        <h2 id="all" className="text-lg font-semibold">{t('interview.yourAnswers')}</h2>
        {d.questions.filter((q) => q.feedback).map((q) => (
          <details key={q.position} className="rounded-2xl border bg-card p-4">
            <summary className="cursor-pointer font-medium">{q.question} <span className="text-sm font-normal text-muted-foreground">({t('interview.pointsOf', { covered: q.feedback!.points.filter((p) => p.hit).length, total: q.feedback!.points.length })})</span></summary>
            <div className="mt-3"><Feedback q={q} /></div>
          </details>
        ))}
      </section>
      <Button asChild className="w-full"><Link to="/learn/interview">{t('interview.again')}</Link></Button>
    </div>
  )
}

function List({ title, items }: { title: string; items: string[] }) {
  return (
    <div>
      <h3 className="text-sm font-semibold">{title}</h3>
      <ul className="mt-1 list-disc space-y-1 pl-5 text-sm">{items.map((x) => <li key={x}>{x}</li>)}</ul>
    </div>
  )
}
