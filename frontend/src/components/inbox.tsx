import { AlertTriangle, ChevronRight, ShieldAlert, ShieldCheck } from 'lucide-react'
import { type FormEvent, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { errorMessage } from '@/lib/errors'
import { type EmailCard, type EmailCategory, realSummary, type Risk, useCheckEmail } from '@/lib/inbox'
import { timeAgo } from '@/lib/jobs'

const CATEGORY_TONE: Record<EmailCategory, string> = {
  INTERVIEW: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-500/15 dark:text-emerald-300',
  OFFER: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-500/15 dark:text-emerald-300',
  ASSESSMENT: 'bg-sky-100 text-sky-800 dark:bg-sky-500/15 dark:text-sky-300',
  APPLICATION_UPDATE: 'bg-muted text-muted-foreground',
  RECRUITER_OUTREACH: 'bg-secondary text-secondary-foreground',
  REJECTION: 'bg-muted text-muted-foreground',
  SPAM: 'bg-muted text-muted-foreground',
  SCAM: 'bg-red-600 text-white',
}

export function CategoryBadge({ category }: { category: EmailCategory }) {
  const { t } = useTranslation()
  return <span className={`rounded-full px-2 py-0.5 text-xs font-semibold ${CATEGORY_TONE[category]}`}>{t(`inbox.cat_${category}`)}</span>
}

/** Big, unmissable warning for likely job scams. Reasons come from the rule-based detector. */
export function ScamWarning({ risk, reasons }: { risk: Risk; reasons: string[] }) {
  const { t } = useTranslation()
  if (risk === 'NONE' || (risk === 'LOW' && reasons.length === 0)) return null
  const high = risk === 'HIGH'
  const medium = risk === 'MEDIUM'
  return (
    <section
      role="alert"
      className={`space-y-2 rounded-2xl border-2 p-4 ${
        high ? 'border-red-600 bg-red-50 text-red-900 dark:bg-red-500/10 dark:text-red-200' : medium ? 'border-amber-500 bg-amber-50 text-amber-900 dark:bg-amber-500/10 dark:text-amber-200' : 'border-input bg-muted'
      }`}
    >
      <p className="flex items-center gap-2 font-bold">
        {high ? <ShieldAlert className="size-5 shrink-0" aria-hidden /> : <AlertTriangle className="size-5 shrink-0" aria-hidden />}
        {t(`inbox.risk_${risk}`)}
      </p>
      <ul className="list-disc space-y-1 pl-5 text-sm">
        {reasons.map((r) => (
          <li key={r}>{r}</li>
        ))}
      </ul>
      {(high || medium) && (
        <p className="text-sm">
          {t('inbox.scamAdvice')}{' '}
          <a className="font-semibold underline" href="https://cybercrime.gov.in/" target="_blank" rel="noopener noreferrer">
            cybercrime.gov.in
          </a>{' '}
          · {t('inbox.helpline')}
        </p>
      )}
    </section>
  )
}

export function EmailRow({ email }: { email: EmailCard }) {
  const { t, i18n } = useTranslation()
  const flagged = email.category === 'SCAM' || email.scamRisk === 'HIGH' || email.scamRisk === 'MEDIUM'
  return (
    <li>
      <Link
        to={`/inbox/${email.id}`}
        className={`flex items-start gap-3 rounded-2xl border p-4 hover:bg-muted/50 focus-visible:outline-2 focus-visible:outline-ring ${flagged ? 'border-red-400' : ''}`}
      >
        <span className="min-w-0 flex-1 space-y-1">
          <span className="flex flex-wrap items-center gap-2">
            <CategoryBadge category={email.category} />
            {flagged && email.category !== 'SCAM' && (
              <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-semibold text-amber-900">{t('inbox.warningSigns')}</span>
            )}
            {email.status === 'REPLIED' && <span className="text-xs text-muted-foreground">{t('inbox.replied')}</span>}
          </span>
          <span className="line-clamp-2 font-semibold">{email.subject}</span>
          <span className="line-clamp-2 text-sm text-muted-foreground">
            {email.company || email.fromName || email.fromEmail} · {timeAgo(email.receivedAt, i18n.language)}
          </span>
          {realSummary(email) && <span className="block text-sm">{realSummary(email)}</span>}
          {email.deadline && <span className="block text-sm font-medium text-primary">{t('inbox.deadline', { deadline: email.deadline })}</span>}
        </span>
        <ChevronRight className="mt-1 size-4 shrink-0 text-muted-foreground" aria-hidden />
      </Link>
    </li>
  )
}

/** Paste any job email/offer and get the scam check. Works without connecting Gmail; nothing is stored. */
export function PasteCheck() {
  const { t } = useTranslation()
  const check = useCheckEmail()
  const [from, setFrom] = useState('')
  const [subject, setSubject] = useState('')
  const [body, setBody] = useState('')
  const submit = (e: FormEvent) => {
    e.preventDefault()
    check.mutate({ from: from || undefined, subject: subject || undefined, body })
  }
  const result = check.data
  // On a small phone the verdict would appear behind the bottom bar: bring it into view.
  const verdict = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (result) verdict.current?.scrollIntoView?.({ block: 'center' })
  }, [result])
  return (
    <section aria-labelledby="paste-title" className="space-y-3 rounded-2xl border p-4">
      <div>
        <h2 id="paste-title" className="font-semibold">{t('inbox.pasteTitle')}</h2>
        <p className="text-sm text-muted-foreground">{t('inbox.pasteBody')}</p>
      </div>
      <form onSubmit={submit} className="space-y-3">
        <div className="space-y-1.5">
          <Label htmlFor="pc-from">{t('inbox.pasteFrom')}</Label>
          <Input id="pc-from" value={from} maxLength={320} placeholder="HR <hr@company.com>" onChange={(e) => setFrom(e.target.value)} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="pc-subject">{t('inbox.pasteSubject')}</Label>
          <Input id="pc-subject" value={subject} maxLength={500} onChange={(e) => setSubject(e.target.value)} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="pc-body">{t('inbox.pasteText')}</Label>
          <Textarea id="pc-body" required rows={5} maxLength={10000} value={body} onChange={(e) => setBody(e.target.value)} />
        </div>
        <Button type="submit" className="w-full" disabled={!body.trim() || check.isPending}>
          {check.isPending ? t('common.loading') : t('inbox.pasteCta')}
        </Button>
      </form>
      {check.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, check.error)}</p>}
      {result && (
        <div ref={verdict} className="space-y-2" aria-live="polite">
          {result.scam.risk === 'NONE' ? (
            <p className="flex items-center gap-2 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-900 dark:bg-emerald-500/10 dark:text-emerald-200">
              <ShieldCheck className="size-5" aria-hidden />
              {t('inbox.noScamSigns')}
            </p>
          ) : (
            <ScamWarning risk={result.scam.risk} reasons={result.scam.reasons} />
          )}
          <p className="text-sm">
            <CategoryBadge category={result.category} /> {result.summary}
          </p>
        </div>
      )}
    </section>
  )
}
