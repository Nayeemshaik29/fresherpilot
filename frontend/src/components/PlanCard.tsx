import { Crown } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { usePlan } from '@/lib/billing'

/** Profile: which plan you're on, what's left this month, and payment IDs for refunds. */
export function PlanCard() {
  const { t, i18n } = useTranslation()
  const plan = usePlan()
  const p = plan.data
  if (!p?.available) return null
  const date = (iso: string) => new Date(iso).toLocaleDateString(i18n.language === 'en' ? 'en-IN' : i18n.language, { day: 'numeric', month: 'short', year: 'numeric' })
  return (
    <section aria-labelledby="plan-title" className="space-y-3 nsb-card p-4">
      <h2 id="plan-title" className="flex items-center gap-2 font-semibold"><Crown className="size-5 text-ring" aria-hidden />{t('plan.title')}</h2>
      {p.pro ? <p>{t('plan.pro', { date: date(p.proUntil!) })}</p> : <p>{t('plan.free', { used: Math.min(p.interviewsThisMonth, p.freeInterviewsPerMonth), total: p.freeInterviewsPerMonth })}</p>}
      <Link to="/pricing" className="flex min-h-12 items-center justify-center rounded-xl bg-primary px-4 font-semibold text-primary-foreground">{p.pro ? t('plan.extend') : t('plan.get', { price: p.priceRupees })}</Link>
      {p.pendingSince && <p role="status" className="text-sm">{t('pricing.upi.pending')}</p>}
      {p.admin && <Link to="/admin/payments" className="flex min-h-12 items-center justify-center rounded-xl border px-4 font-semibold">{t('profile.adminPayments')}</Link>}
      {p.payments.length > 0 && (
        <details className="text-sm">
          <summary className="min-h-11 cursor-pointer content-center">{t('plan.payments')}</summary>
          <ul className="space-y-1 text-muted-foreground">{p.payments.map((x) => <li key={x.paidAt}>{date(x.paidAt)} · ₹{x.amountRupees} · {x.days} {t('plan.days')}{x.paymentId && <> · <span className="font-mono">{x.paymentId}</span></>}</li>)}</ul>
        </details>
      )}
    </section>
  )
}
