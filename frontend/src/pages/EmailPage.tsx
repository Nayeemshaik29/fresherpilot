import { ArrowLeft, Check, Send, Sparkles } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router-dom'
import { CategoryBadge, ScamWarning } from '@/components/inbox'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { errorMessage } from '@/lib/errors'
import { type Draft, useDraft, useEmail, useSendReply, useSetEmailStatus } from '@/lib/inbox'
import { timeAgo } from '@/lib/jobs'

export function EmailPage() {
  const { t, i18n } = useTranslation()
  const id = Number(useParams().id)
  const email = useEmail(id)
  const markDone = useSetEmailStatus(id)

  if (email.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-muted" aria-hidden />
  if (!email.data) {
    return (
      <div className="space-y-3">
        <p>{email.isError ? errorMessage(t, email.error) : t('inbox.notFound')}</p>
        <Button asChild variant="outline"><Link to="/inbox">{t('inbox.back')}</Link></Button>
      </div>
    )
  }
  const { email: e, body } = email.data
  const blocked = e.category === 'SCAM' || e.scamRisk === 'HIGH'

  return (
    <div className="space-y-5">
      <Link to="/inbox" className="inline-flex min-h-10 items-center gap-1 text-sm text-muted-foreground">
        <ArrowLeft className="size-4" aria-hidden />
        {t('inbox.back')}
      </Link>
      <header className="space-y-2">
        <CategoryBadge category={e.category} />
        <h1 className="text-xl font-bold">{e.subject}</h1>
        <p className="text-sm text-muted-foreground">
          {e.fromName ? `${e.fromName} · ` : ''}
          <span className="break-all">{e.fromEmail}</span> · {timeAgo(e.receivedAt, i18n.language)}
        </p>
        {e.summary && <p className="text-sm">{e.summary}</p>}
      </header>

      <ScamWarning risk={e.scamRisk} reasons={e.scamReasons} />

      <article className="max-h-96 overflow-y-auto rounded-2xl bg-muted p-4 text-sm whitespace-pre-line break-words">{body}</article>

      {e.status === 'REPLIED' ? (
        <p className="flex items-center gap-2 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-900 dark:bg-emerald-500/10 dark:text-emerald-200">
          <Check className="size-4" aria-hidden />
          {t('inbox.repliedNote')}
        </p>
      ) : blocked ? (
        <p className="rounded-xl bg-red-50 p-3 text-sm font-medium text-red-900 dark:bg-red-500/10 dark:text-red-200">{t('inbox.replyBlocked')}</p>
      ) : (
        <ReplyComposer id={id} medium={e.scamRisk === 'MEDIUM'} />
      )}

      {e.status === 'NEW' && (
        <Button variant="ghost" className="w-full" disabled={markDone.isPending} onClick={() => markDone.mutate('DONE')}>
          {t('inbox.markDone')}
        </Button>
      )}
    </div>
  )
}

/** Draft → user edits → Send → explicit confirm. Nothing is sent without both taps. */
function ReplyComposer({ id, medium }: { id: number; medium: boolean }) {
  const { t } = useTranslation()
  const draft = useDraft(id)
  const send = useSendReply(id)
  const [reply, setReply] = useState<Draft | null>(null)
  const [ack, setAck] = useState(false)
  const [confirming, setConfirming] = useState(false)

  if (send.isSuccess) {
    return <p role="status" className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-900 dark:bg-emerald-500/10 dark:text-emerald-200">{t('inbox.sent')}</p>
  }

  if (!reply) {
    return (
      <div className="space-y-2">
        <Button className="w-full" disabled={draft.isPending} onClick={() => draft.mutate(undefined, { onSuccess: setReply })}>
          <Sparkles aria-hidden />
          {draft.isPending ? t('inbox.drafting') : t('inbox.draftReply')}
        </Button>
        {draft.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, draft.error)}</p>}
      </div>
    )
  }

  const canSend = reply.subject.trim() && reply.body.trim() && (!medium || ack)
  return (
    <section aria-labelledby="reply-title" className="space-y-3 rounded-2xl border p-4">
      <h2 id="reply-title" className="font-semibold">{t('inbox.yourReply')}</h2>
      <p className="text-xs text-muted-foreground">{reply.draftedBy === 'ai' ? t('inbox.draftedByAi') : t('inbox.draftedByTemplate')}</p>
      <p className="text-sm">{t('inbox.to')} <span className="font-medium break-all">{reply.to}</span></p>
      <div className="space-y-1.5">
        <Label htmlFor="reply-subject">{t('inbox.subject')}</Label>
        <Input id="reply-subject" value={reply.subject} maxLength={200} onChange={(e) => { setConfirming(false); setReply({ ...reply, subject: e.target.value }) }} />
      </div>
      <div className="space-y-1.5">
        <Label htmlFor="reply-body">{t('inbox.message')}</Label>
        <Textarea id="reply-body" rows={9} value={reply.body} maxLength={5000} onChange={(e) => { setConfirming(false); setReply({ ...reply, body: e.target.value }) }} />
      </div>
      {medium && (
        <div className="flex items-start gap-3">
          <Checkbox id="ack" checked={ack} onCheckedChange={(v) => setAck(v === true)} className="mt-1 size-5" />
          <Label htmlFor="ack" className="leading-snug font-normal">{t('inbox.ackRisk')}</Label>
        </div>
      )}
      {send.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, send.error)}</p>}
      {confirming ? (
        <div className="space-y-2 rounded-xl bg-secondary p-3">
          <p className="text-sm font-medium">{t('inbox.confirmSend', { to: reply.to })}</p>
          <div className="flex gap-2">
            <Button variant="outline" className="flex-1" onClick={() => setConfirming(false)}>{t('common.cancel')}</Button>
            <Button className="flex-1" disabled={send.isPending} onClick={() => send.mutate({ subject: reply.subject, body: reply.body, acknowledgeRisk: ack })}>
              <Send aria-hidden />
              {send.isPending ? t('inbox.sending') : t('inbox.confirmCta')}
            </Button>
          </div>
        </div>
      ) : (
        <Button className="w-full" disabled={!canSend} onClick={() => setConfirming(true)}>
          <Send aria-hidden />
          {t('inbox.send')}
        </Button>
      )}
    </section>
  )
}
