import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from './api'
import { useToken } from './auth'
import { DEMO } from './demo'

export interface Plan {
  available: boolean
  live: boolean
  pro: boolean
  proUntil: string | null
  priceRupees: number
  days: number
  freeInterviewsPerMonth: number
  interviewsThisMonth: number
  payments: { paymentId: string; amountRupees: number; paidAt: string; days: number }[]
}

interface Checkout { mode: 'production' | 'sandbox'; orderId: string; paymentSessionId: string; amount: number }
interface CashfreeResult { error?: { message?: string; code?: string }; paymentDetails?: unknown; redirect?: boolean }
interface CashfreeInstance { checkout(o: { paymentSessionId: string; redirectTarget: '_modal' | '_self' }): Promise<CashfreeResult> }
type CashfreeFactory = (o: { mode: 'production' | 'sandbox' }) => CashfreeInstance

export function usePlan() {
  const token = useToken()
  return useQuery({ queryKey: ['billing'], queryFn: () => api.get<Plan>('/api/billing'), enabled: Boolean(token) && !DEMO })
}

/** Cashfree's own checkout script, loaded only when someone taps Pay. */
let script: Promise<CashfreeFactory> | null = null
function cashfree(): Promise<CashfreeFactory> {
  script ??= new Promise((resolve, reject) => {
    const s = document.createElement('script')
    s.src = 'https://sdk.cashfree.com/js/v3/cashfree.js'
    s.onload = () => resolve((window as unknown as { Cashfree: CashfreeFactory }).Cashfree)
    s.onerror = () => {
      script = null
      reject(new ApiError(0, 'checkout_blocked', "Cashfree's payment window couldn't load. Check your connection, turn off ad blockers for this site, and try again."))
    }
    document.head.append(s)
  })
  return script
}

export class Cancelled extends Error {}

/** A 10-digit Indian mobile number (Cashfree requires one on every order). */
export const validPhone = (p: string) => /^[6-9][0-9]{9}$/.test(p.replace(/\D/g, '').slice(-10))
export const cleanPhone = (p: string) => p.replace(/\D/g, '').slice(-10)

/** Asks our server to check an order with Cashfree. The Plan it returns is the source of truth. */
export const confirmOrder = (orderId: string) => api.post<Plan>('/api/billing/confirm', { orderId })

/** Opens Cashfree's checkout. Resolves after our server has asked Cashfree whether the order was paid. */
export function usePayForPro() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async (phone: string) => {
      const [factory, order] = await Promise.all([cashfree(), api.post<Checkout>('/api/billing/checkout', { phone: cleanPhone(phone) })])
      const result = await factory({ mode: order.mode }).checkout({ paymentSessionId: order.paymentSessionId, redirectTarget: '_modal' })
      // Whatever the window says, our server asks Cashfree; it never trusts the browser.
      const plan = await confirmOrder(order.orderId)
      if (!plan.pro && result.error) {
        const msg = result.error.message ?? ''
        if (/clos|cancel|abort|dismiss/i.test(msg + (result.error.code ?? ''))) throw new Cancelled()
        throw new ApiError(0, 'payment_failed', msg || 'The payment did not go through. No money was taken.')
      }
      return plan
    },
    onSuccess: (plan) => {
      qc.setQueryData(['billing'], plan)
      // Cashfree's notice can finish a payment a few seconds later.
      if (!plan.pro) setTimeout(() => void qc.invalidateQueries({ queryKey: ['billing'] }), 4000)
    },
  })
}

export const isProRequired = (e: unknown) => e instanceof ApiError && e.code === 'pro_required'
