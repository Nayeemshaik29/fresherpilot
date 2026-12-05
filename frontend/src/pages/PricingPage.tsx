import { Check, Crown, Loader2, Sparkles } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { m } from 'motion/react'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router-dom'
import { PublicPage } from '@/components/PublicPage'
import { Tilt3D } from '@/components/Tilt3D'
import { Button } from '@/components/ui/button'
import { useToken } from '@/lib/auth'
import { Cancelled, cleanPhone, confirmOrder, usePayForPro, usePlan, validPhone } from '@/lib/billing'
import { BUSINESS } from '@/lib/business'
import { errorMessage } from '@/lib/errors'

const FREE = ['f1', 'f2', 'f3', 'f4', 'f5'] as const
const PRO = ['p1', 'p2', 'p3'] as const

export function PricingPage() {
  const { t } = useTranslation()
  return (
    <PublicPage title={t('pricing.title')} lead={t('pricing.lead')}>
      <div className="grid gap-4 sm:grid-cols-2">
        <section className="rounded-3xl border bg-card p-5" aria-labelledby="free-plan">
          <h2 id="free-plan" className="text-lg font-bold">{t('pricing.free')}</h2>
          <p className="mt-1 font-heading text-3xl font-extrabold">₹0</p>
          <List items={FREE.map((k) => t(`pricing.${k}`))} />
        </section>
        <Tilt3D className="rounded-3xl">
          <section className="relative overflow-hidden rounded-3xl bg-teal-deep p-5 text-pearl dark:border" aria-labelledby="pro-plan">
            <m.span aria-hidden className="absolute -top-16 -right-16 size-48 rounded-full bg-lime/25 blur-2xl" animate={{ scale: [1, 1.15, 1] }} transition={{ duration: 5, repeat: Infinity }} />
            <h2 id="pro-plan" className="relative flex items-center gap-2 text-lg font-bold"><Crown className="size-5 text-lime" aria-hidden />{t('pricing.pro')}</h2>
            <p className="relative mt-1"><span className="font-heading text-4xl font-extrabold">₹{BUSINESS.price}</span> <span className="text-pearl/80">{t('pricing.per', { days: BUSINESS.days })}</span></p>
            <p className="relative text-sm text-pearl/80">{t('pricing.noRenew')}</p>
            <List items={[t('pricing.allFree'), ...PRO.map((k) => t(`pricing.${k}`))]} tone="pro" />
            <div className="relative mt-5"><Buy /></div>
          </section>
        </Tilt3D>
      </div>
      <ul className="space-y-3 text-sm">
        {(['q1', 'q2', 'q3', 'q4'] as const).map((q) => (
          <li key={q} className="rounded-2xl border bg-card p-4"><p className="font-semibold">{t(`pricing.${q}`)}</p><p className="mt-1 text-muted-foreground">{t(`pricing.${q}a`, { days: BUSINESS.refundDays, price: BUSINESS.price })}</p></li>
        ))}
      </ul>
      <p className="text-sm text-muted-foreground">{t('pricing.legal')} <Link className="underline" to="/terms">{t('site.terms')}</Link> · <Link className="underline" to="/refunds">{t('site.refunds')}</Link></p>
    </PublicPage>
  )
}

function List({ items, tone }: { items: string[]; tone?: 'pro' }) {
  return (
    <ul className="relative mt-4 space-y-2.5">
      {items.map((x) => (
        <li key={x} className="flex items-start gap-2 text-sm">
          <span className={`mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-full ${tone ? 'bg-lime text-teal-deep' : 'bg-secondary text-secondary-foreground'}`}><Check className="size-3.5" aria-hidden /></span>{x}
        </li>
      ))}
    </ul>
  )
}

const PHONE_KEY = 'fp-pay-phone'
const savedPhone = () => {
  try {
    return localStorage.getItem(PHONE_KEY) ?? ''
  }
  catch {
    return ''
  }
}

/** The pay button, or why it can't be shown. Shared with Profile and the "Pro needed" prompts. */
export function Buy() {
  const { t, i18n } = useTranslation()
  const token = useToken()
  const plan = usePlan()
  const pay = usePayForPro()
  const qc = useQueryClient()
  const [phone, setPhone] = useState(savedPhone)
  const [params, setParams] = useSearchParams()
  const returned = params.get('order_id')
  // Back from a bank or UPI page Cashfree opened: ask our server to check that order once.
  useEffect(() => {
    if (!token || !returned || !/^nsb_[a-f0-9]{24}$/.test(returned)) return
    void confirmOrder(returned).then((p) => qc.setQueryData(['billing'], p)).finally(() => {
      setParams((x) => {
        x.delete('order_id')
        return x
      }, { replace: true })
    })
  }, [token, returned, qc, setParams])
  const p = plan.data
  const lime = 'flex min-h-14 w-full items-center justify-center gap-2 rounded-xl bg-lime px-4 text-lg font-bold text-teal-deep disabled:opacity-60'
  if (!token) return <Link to="/signin" className={lime}>{t('pricing.signIn')}</Link>
  if (plan.isLoading) return <div className="h-14 animate-pulse rounded-xl bg-pearl/20" />
  if (p && !p.available) return <p className="text-sm text-pearl/85">{t('pricing.off')}</p>
  const until = p?.proUntil && new Date(p.proUntil).toLocaleDateString(i18n.language === 'en' ? 'en-IN' : i18n.language, { day: 'numeric', month: 'long', year: 'numeric' })
  const failed = pay.isError && !(pay.error instanceof Cancelled)
  const phoneOk = validPhone(phone)
  const start = () => {
    if (!phoneOk) return
    try {
      localStorage.setItem(PHONE_KEY, cleanPhone(phone))
    }
    catch {
      // private mode: just don't remember it
    }
    pay.mutate(phone)
  }
  return (
    <div className="space-y-2">
      {p?.pro && <p className="flex items-center gap-2 font-semibold"><Sparkles className="size-4 text-lime" aria-hidden />{t('pricing.youHave', { date: until })}</p>}
      <label className="block space-y-1">
        <span className="text-sm font-medium">{t('pricing.phone')}</span>
        <input type="tel" inputMode="numeric" autoComplete="tel-national" maxLength={14} value={phone} onChange={(e) => setPhone(e.target.value)}
          placeholder="98765 43210" aria-invalid={phone.length > 0 && !phoneOk}
          className="h-12 w-full rounded-xl border border-pearl/30 bg-pearl/10 px-3 text-base text-pearl placeholder:text-pearl/50" />
        <span className="block text-xs text-pearl/70">{t('pricing.phoneWhy')}</span>
      </label>
      <button type="button" className={lime} disabled={pay.isPending || !phoneOk} onClick={start}>
        {pay.isPending ? <><Loader2 className="size-5 animate-spin" aria-hidden />{t('pricing.paying')}</> : p?.pro ? t('pricing.extend', { price: BUSINESS.price, days: BUSINESS.days }) : t('pricing.buy', { price: BUSINESS.price })}
      </button>
      {p && !p.live && <p className="text-xs text-pearl/70">{t('pricing.testMode')}</p>}
      {pay.isSuccess && pay.data.pro && <p role="status" className="font-semibold">{t('pricing.thanks')}</p>}
      {pay.isSuccess && !pay.data.pro && <p role="status">{t('pricing.pending')}</p>}
      {failed && <p role="alert" className="text-sm font-medium text-[#ffb4a8]">{errorMessage(t, pay.error)}</p>}
    </div>
  )
}

/** Shown where a free limit is reached. */
export function ProNeeded({ message }: { message: string }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-3 rounded-2xl bg-teal-deep p-4 text-pearl dark:border">
      <p className="flex items-start gap-2"><Crown className="mt-0.5 size-5 shrink-0 text-lime" aria-hidden />{message}</p>
      <Button asChild className="w-full bg-lime text-teal-deep hover:bg-lime/90"><Link to="/pricing">{t('pricing.see', { price: BUSINESS.price })}</Link></Button>
    </div>
  )
}
