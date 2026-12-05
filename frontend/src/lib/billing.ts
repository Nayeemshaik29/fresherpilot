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
  /** A UTR is waiting for the owner's check. */
  pendingSince: string | null
  /** The latest claim was refused (no matching money). */
  rejectedAt: string | null
  /** This account approves payments. */
  admin: boolean
}

export interface UpiCheckout { orderId: string; upiId: string; payeeName: string; amount: number; upiLink: string }
export interface Claim { orderId: string; utr: string; amountRupees: number; email: string | null; name: string | null; claimedAt: string }

export function usePlan() {
  const token = useToken()
  return useQuery({ queryKey: ['billing'], queryFn: () => api.get<Plan>('/api/billing'), enabled: Boolean(token) && !DEMO })
}


/** The UPI reference number: exactly 12 digits (spaces allowed while typing). */
export const cleanUtr = (u: string) => u.replace(/\D/g, '')
export const validUtr = (u: string) => /^[0-9]{12}$/.test(cleanUtr(u))

/** Opens (or reuses) a UPI order: our UPI id, the amount, and a link that opens the payer's UPI app. */
export function useUpiCheckout() {
  return useMutation({ mutationFn: () => api.post<UpiCheckout>('/api/billing/checkout', {}) })
}

/** "I've paid": sends the UTR. Pro turns on when the owner has checked the money arrived. */
export function useClaimPayment() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ orderId, utr }: { orderId: string; utr: string }) => api.post<Plan>('/api/billing/claim', { orderId, utr: cleanUtr(utr) }),
    onSuccess: (plan) => qc.setQueryData(['billing'], plan),
  })
}

/** Owner only: payments waiting for a check. */
export function useClaims(enabled: boolean) {
  return useQuery({ queryKey: ['billing', 'claims'], queryFn: () => api.get<Claim[]>('/api/billing/claims'), enabled })
}

export function useReviewClaim() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ orderId, approve }: { orderId: string; approve: boolean }) => api.post<void>(`/api/billing/claims/${orderId}/${approve ? 'approve' : 'reject'}`, {}),
    onSuccess: () => void qc.invalidateQueries({ queryKey: ['billing'] }),
  })
}

export const isProRequired = (e: unknown) => e instanceof ApiError && e.code === 'pro_required'
