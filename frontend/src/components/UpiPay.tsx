import { Loader2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { type UpiCheckout, useClaimPayment } from '@/lib/billing'
import { errorMessage } from '@/lib/errors'
import { currentIos } from '@/lib/platform'
import { upiAppLinks } from '@/lib/upiApps'

/**
 * Pay with Google Pay, PhonePe or Paytm (amount and payee filled in by the app link), then tap "I've paid". The owner
 * matches the payment note and amount in their own UPI app before Pro turns on.
 */
export function UpiPay({ order }: { order: UpiCheckout }) {
  const { t } = useTranslation()
  const claim = useClaimPayment()
  const apps = upiAppLinks(order.upiLink, currentIos())
  return (
    <div className="space-y-4 rounded-2xl bg-pearl p-4 text-teal-deep" data-testid="upi-pay">
      <p className="font-semibold">{t('pricing.upi.step1', { price: order.amount / 100 })}</p>
      <div className="flex flex-col gap-2" role="group" aria-label={t('pricing.upi.payWith')}>
        {apps.map((a) => (
          <a key={a.id} href={a.href} className="flex min-h-12 items-center justify-center rounded-xl bg-teal-deep px-4 font-bold text-pearl">
            {a.name}
          </a>
        ))}
      </div>
      <p className="font-semibold">{t('pricing.upi.step2')}</p>
      <button type="button" disabled={claim.isPending} onClick={() => claim.mutate(order.orderId)}
        className="flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-lime px-4 font-bold text-teal-deep disabled:opacity-60">
        {claim.isPending && <Loader2 className="size-5 animate-spin" aria-hidden />}{t('pricing.upi.paid')}
      </button>
      {claim.isError && <p role="alert" className="text-sm font-medium text-red-700">{errorMessage(t, claim.error)}</p>}
    </div>
  )
}
