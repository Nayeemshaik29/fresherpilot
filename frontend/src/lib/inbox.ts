import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './api'
import { useToken } from './auth'

export type Risk = 'NONE' | 'LOW' | 'MEDIUM' | 'HIGH'
export type EmailCategory = 'INTERVIEW' | 'ASSESSMENT' | 'OFFER' | 'REJECTION' | 'APPLICATION_UPDATE' | 'RECRUITER_OUTREACH' | 'SPAM' | 'SCAM'
export type InboxFilter = 'needs_reply' | 'all' | 'scams'

export interface GmailStatus {
  available: boolean
  connected: boolean
  email: string | null
  lastSyncAt: string | null
  syncing: boolean
}

export interface EmailCard {
  id: number
  fromName: string | null
  fromEmail: string | null
  subject: string | null
  receivedAt: string | null
  category: EmailCategory
  company: string | null
  role: string | null
  summary: string | null
  needsReply: boolean
  deadline: string | null
  scamRisk: Risk
  scamReasons: string[]
  status: 'NEW' | 'REPLIED' | 'DONE'
}

export interface EmailDetail {
  email: EmailCard
  body: string | null
  replyTo: string | null
}

export interface Draft {
  to: string
  subject: string
  body: string
  draftedBy: 'ai' | 'template'
}

export interface CheckResult {
  scam: { risk: Risk; score: number; reasons: string[] }
  category: EmailCategory
  summary: string | null
}

export function useGmailStatus() {
  const token = useToken()
  return useQuery({
    queryKey: ['gmail', 'status'],
    queryFn: () => api.get<GmailStatus>('/api/gmail/status'),
    enabled: Boolean(token),
    refetchInterval: (q) => (q.state.data?.syncing ? 3000 : false),
  })
}

export function useInbox(filter: InboxFilter, enabled = true) {
  return useQuery({ queryKey: ['inbox', filter], queryFn: () => api.get<EmailCard[]>(`/api/inbox?filter=${filter}`), enabled })
}

export function useEmail(id: number) {
  return useQuery({ queryKey: ['inbox', 'email', id], queryFn: () => api.get<EmailDetail>(`/api/inbox/${id}`) })
}

/** Starts Google's consent screen in the same tab (works in installed PWAs; popups often don't). */
export function useConnectGmail() {
  return useMutation({
    mutationFn: () => api.post<{ url: string }>('/api/gmail/connect', {}),
    onSuccess: ({ url }) => window.location.assign(url),
  })
}

export function useDisconnectGmail() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api.del('/api/gmail'),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['gmail'] })
      qc.removeQueries({ queryKey: ['inbox'] })
    },
  })
}

export function useSyncInbox() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<void>('/api/inbox/sync', {}),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['gmail', 'status'] }),
  })
}

export function useDraft(id: number) {
  return useMutation({ mutationFn: () => api.post<Draft>(`/api/inbox/${id}/draft`, {}) })
}

export function useSendReply(id: number) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (req: { subject: string; body: string; acknowledgeRisk: boolean }) => api.post<void>(`/api/inbox/${id}/send`, req),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['inbox'] }),
  })
}

export function useSetEmailStatus(id: number) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (status: 'NEW' | 'DONE') => api.put<void>(`/api/inbox/${id}/status`, { status }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['inbox'] }),
  })
}

export function useCheckEmail() {
  return useMutation({
    mutationFn: (req: { from?: string; replyTo?: string; subject?: string; body: string }) => api.post<CheckResult>('/api/inbox/check', req),
  })
}

/** A summary worth showing: not empty and not just the subject again (basic sorting has no real summary). */
export function realSummary(e: { subject?: string | null; summary?: string | null }): string | null {
  const s = e.summary?.trim()
  if (!s) return null
  return s.toLowerCase() === (e.subject ?? '').trim().toLowerCase() ? null : s
}
