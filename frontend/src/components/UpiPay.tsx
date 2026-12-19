import { Check, Copy, Loader2, Smartphone } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { cleanUtr, type UpiCheckout, useClaimPayment, validUtr } from '@/lib/billing'
import { errorMessage } from '@/lib/errors'
import { currentIos } from '@/lib/platform'
import { upiAppLinks } from '@/lib/upiApps'

/**
 * Pay by UPI to our business QR, then type the 12-digit UTR. On a phone, "Open UPI app" fills everything in; on a
 * computer, scan the QR. The QR is drawn here in the browser (no outside service sees the order).
 */
export function UpiPay({ order }: { order: UpiCheckout }) {
  const { t } = useTranslation()
  const claim = useClaimPayment()
  const [qr, setQr] = useState<string | null>(null)
  const [utr, setUtr] = useState('')
  const [noOpen, setNoOpen] = useState(false)
  const [copied, setCopied] = useState(false)
  const timer = useRef<number | undefined>(undefined)
  useEffect(() => {
    let live = true
    void import('qrcode').then((q) => q.toDataURL(order.upiLink, { margin: 1, width: 240, color: { dark: '#06302f', light: '#ffffff' } }))
      .then((url) => {
        if (live) setQr(url)
      })
    return () => {
      live = false
    }
  }, [order.upiLink])
  const apps = upiAppLinks(order.upiLink, currentIos())
  // When an app opens, this page goes to the background. If it is still in front after a moment, nothing opened
  // (app not installed, or the browser refused), so show the backup ways to pay.
  const tried = () => {
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => {
      if (document.visibilityState === 'visible') setNoOpen(true)
    }, 2000)
  }
  useEffect(() => {
    const away = () => {
      if (document.visibilityState === 'hidden') window.clearTimeout(timer.current)
    }
    document.addEventListener('visibilitychange', away)
    return () => {
      document.removeEventListener('visibilitychange', away)
      window.clearTimeout(timer.current)
    }
  }, [])
  // Copied without ever showing the id on screen.
  const copyId = () => {
    void navigator.clipboard?.writeText(order.upiId).then(() => setCopied(true))
  }
  const ok = validUtr(utr)
  const digits = cleanUtr(utr).length
  const hasLetters = /[A-Za-z]/.test(utr)
  return (
    <div className="space-y-4 rounded-2xl bg-pearl p-4 text-teal-deep" data-testid="upi-pay">
      <p className="font-semibold">{t('pricing.upi.step1', { price: order.amount / 100 })}</p>
      <div className="flex flex-wrap gap-2" role="group" aria-label={t('pricing.upi.payWith')}>
        {apps.map((a) => (
          <a key={a.id} href={a.href} onClick={tried} className="flex min-h-12 flex-1 basis-28 items-center justify-center rounded-xl bg-teal-deep px-3 text-center font-bold text-pearl">
            {a.name}
          </a>
        ))}
      </div>
      <a href={order.upiLink} onClick={tried} className="flex min-h-12 items-center justify-center gap-2 rounded-xl border-2 border-teal-deep px-4 font-bold text-teal-deep">
        <Smartphone className="size-5" aria-hidden />{t('pricing.upi.openApp')}
      </a>
      <div className="flex flex-col items-center gap-2">
        {qr ? <img src={qr} alt={t('pricing.upi.qrAlt')} width={200} height={200} className="rounded-lg" />
          : <div className="size-[200px] animate-pulse rounded-lg bg-teal-deep/10" />}
        <p className="text-sm">{t('pricing.upi.scan')}</p>
      </div>
      {noOpen && (
        <div role="status" className="space-y-2 rounded-xl bg-teal-deep/10 p-3 text-sm" data-testid="upi-noopen">
          <p className="font-semibold">{t('pricing.upi.noOpenTitle')}</p>
          <p>{t('pricing.upi.noOpenQr')}</p>
          <button type="button" onClick={copyId} className="flex min-h-12 w-full items-center justify-center gap-2 rounded-xl border border-teal-deep/30 font-medium">
            {copied ? <Check className="size-4" aria-hidden /> : <Copy className="size-4" aria-hidden />}
            {copied ? t('pricing.upi.copied') : t('pricing.upi.copyId')}
          </button>
          <p>{t('pricing.upi.noOpenCopy')}</p>
        </div>
      )}
      <label className="block space-y-1">
        <span className="font-semibold">{t('pricing.upi.step2')}</span>
        <input inputMode="numeric" autoComplete="off" maxLength={16} value={utr} onChange={(e) => setUtr(e.target.value)} placeholder="5123 4567 8901"
          aria-invalid={utr.length > 0 && !ok} className="h-12 w-full rounded-xl border border-teal-deep/30 bg-white px-3 text-base tracking-wider" />
        <span className="block text-xs text-teal-deep/75">{t('pricing.upi.utrHelp')}</span>
        {utr.length > 0 && !ok && (
          <span role="status" className="block text-sm font-medium text-red-700" data-testid="utr-hint">
            {hasLetters ? t('pricing.upi.utrLetters') : t('pricing.upi.utrCount', { n: digits })}
          </span>
        )}
      </label>
      <button type="button" disabled={!ok || claim.isPending} onClick={() => claim.mutate({ orderId: order.orderId, utr })}
        className="flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-lime px-4 font-bold text-teal-deep disabled:opacity-60">
        {claim.isPending && <Loader2 className="size-5 animate-spin" aria-hidden />}{t('pricing.upi.paid')}
      </button>
      {claim.isError && <p role="alert" className="text-sm font-medium text-red-700">{errorMessage(t, claim.error)}</p>}
    </div>
  )
}
