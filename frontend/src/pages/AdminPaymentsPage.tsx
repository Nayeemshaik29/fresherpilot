import { Check, X } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { Button } from '@/components/ui/button'
import { usePlan, useClaims, useReviewClaim } from '@/lib/billing'
import { errorMessage } from '@/lib/errors'
import { timeAgo } from '@/lib/jobs'

/**
 * Owner only: UPI payments waiting for a check. Open your business UPI app, find the payment with this note, amount and time, then Approve (30 days of Pro) or Reject (no such payment; the user is told and can try again).
 */
export function AdminPaymentsPage() {
  const { t, i18n } = useTranslation()
  const plan = usePlan()
  const admin = Boolean(plan.data?.admin)
  const claims = useClaims(admin)
  const review = useReviewClaim()
  if (plan.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-muted" />
  if (!admin) {
    return (
      <div className="space-y-4 py-10 text-center">
        <h1 className="font-heading text-3xl font-extrabold tracking-tight">{t('notFound.title')}</h1>
        <Button asChild className="w-full"><Link to="/">{t('notFound.home')}</Link></Button>
      </div>
    )
  }
  const list = claims.data ?? []
  return (
    <div className="space-y-4">
      <h1 className="text-3xl font-extrabold tracking-tight">{t('admin.title')}</h1>
      <p className="text-sm text-muted-foreground">{t('admin.how')}</p>
      {claims.isLoading && <div className="h-24 animate-pulse rounded-2xl bg-muted" />}
      {!claims.isLoading && list.length === 0 && <EmptyState text={t('admin.empty')} />}
      <ul className="space-y-3">
        {list.map((c) => (
          <li key={c.orderId} className="space-y-2 nsb-card p-4">
            <p className="text-lg font-bold">{t('admin.note', { code: c.orderId.slice(4, 12) })}</p>
            {c.utr && <p className="text-sm tracking-wider">UTR {c.utr}</p>}
            <p className="text-sm">₹{c.amountRupees} · {c.name ?? ''} {c.email ? `· ${c.email}` : ''}</p>
            <p className="text-xs text-muted-foreground">{t('admin.claimed', { when: timeAgo(c.claimedAt, i18n.language) })}</p>
            <div className="flex flex-wrap gap-2">
              <Button className="flex-1" disabled={review.isPending} onClick={() => review.mutate({ orderId: c.orderId, approve: true })}>
                <Check aria-hidden />{t('admin.approve')}
              </Button>
              <Button variant="outline" className="flex-1" disabled={review.isPending} onClick={() => review.mutate({ orderId: c.orderId, approve: false })}>
                <X aria-hidden />{t('admin.reject')}
              </Button>
            </div>
          </li>
        ))}
      </ul>
      <Button asChild variant="outline" className="w-full"><Link to="/admin">{t('dash.back')}</Link></Button>
      {review.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, review.error)}</p>}
    </div>
  )
}
