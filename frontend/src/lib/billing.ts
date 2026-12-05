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

interface Checkout { keyId: string; orderId: string; amount: number; currency: string; name: string | null; email: string }
interface RazorpayResult { razorpay_order_id: string; razorpay_payment_id: string; razorpay_signature: string }
interface RazorpayInstance { open(): void; on(event: 'payment.failed', cb: (r: { error?: { description?: string } }) => void): void }
type RazorpayCtor = new (options: Record<string, unknown>) => RazorpayInstance

export function usePlan() {
  const token = useToken()
  return useQuery({ queryKey: ['billing'], queryFn: () => api.get<Plan>('/api/billing'), enabled: Boolean(token) && !DEMO })
}

/** Razorpay's own checkout script, loaded only when someone taps Pay. */
let script: Promise<RazorpayCtor> | null = null
function razorpay(): Promise<RazorpayCtor> {
  script ??= new Promise((resolve, reject) => {
    const s = document.createElement('script')
    s.src = 'https://checkout.razorpay.com/v1/checkout.js'
    s.onload = () => resolve((window as unknown as { Razorpay: RazorpayCtor }).Razorpay)
    s.onerror = () => {
      script = null
      reject(new ApiError(0, 'checkout_blocked', "Razorpay's payment window couldn't load. Check your connection, turn off ad blockers for this site, and try again."))
    }
    document.head.append(s)
  })
  return script
}

export class Cancelled extends Error {}

/** Opens Razorpay. Resolves after our server has checked the payment's signature; the Plan is the source of truth. */
export function usePayForPro() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      const [Razorpay, order] = await Promise.all([razorpay(), api.post<Checkout>('/api/billing/checkout', {})])
      const result = await new Promise<RazorpayResult>((resolve, reject) => {
        const rzp = new Razorpay({
          key: order.keyId,
          order_id: order.orderId,
          amount: order.amount,
          currency: order.currency,
          name: 'NoScamBro',
          description: 'Pro for 30 days. Does not renew by itself.',
          prefill: { name: order.name ?? undefined, email: order.email },
          theme: { color: '#06302f' },
          handler: resolve,
          modal: { ondismiss: () => reject(new Cancelled()), confirm_close: true },
        })
        rzp.on('payment.failed', (r) => reject(new ApiError(0, 'payment_failed', r.error?.description ?? 'The payment did not go through. No money was taken.')))
        rzp.open()
      })
      return api.post<Plan>('/api/billing/confirm', { orderId: result.razorpay_order_id, paymentId: result.razorpay_payment_id, signature: result.razorpay_signature })
    },
    onSuccess: (plan) => {
      qc.setQueryData(['billing'], plan)
      // Webhooks can finish an authorized payment a few seconds later.
      if (!plan.pro) setTimeout(() => void qc.invalidateQueries({ queryKey: ['billing'] }), 4000)
    },
  })
}

export const isProRequired = (e: unknown) => e instanceof ApiError && e.code === 'pro_required'
