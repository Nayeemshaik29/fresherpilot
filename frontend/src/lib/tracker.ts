import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './api'
import { useToken } from './auth'

export const STAGES = ['SAVED', 'APPLIED', 'ASSESSMENT', 'INTERVIEW', 'OFFER', 'REJECTED'] as const
export type Stage = (typeof STAGES)[number]

export interface Application {
  id: number
  jobId: number | null
  company: string
  role: string
  applyUrl: string | null
  stage: Stage
  source: 'MANUAL' | 'JOB' | 'EMAIL'
  notes: string | null
  createdAt: string
  stageChangedAt: string
}

export interface TrackerEvent {
  fromStage: Stage | null
  toStage: Stage
  cause: 'user' | 'email'
  emailId: number | null
  emailSubject: string | null
  createdAt: string
}

export function useApplications() {
  const token = useToken()
  return useQuery({ queryKey: ['applications'], queryFn: () => api.get<Application[]>('/api/applications'), enabled: Boolean(token) })
}

export function useApplicationEvents(id: number, enabled: boolean) {
  return useQuery({ queryKey: ['applications', id, 'events'], queryFn: () => api.get<TrackerEvent[]>(`/api/applications/${id}/events`), enabled })
}

export function useCreateApplication() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (req: { jobId?: number; company?: string; role?: string; applyUrl?: string; stage?: Stage }) =>
      api.post<Application>('/api/applications', req),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['applications'] }),
  })
}

/** Optimistic: the card jumps columns immediately and rolls back if the server refuses. */
export function useUpdateApplication() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ id, ...body }: { id: number; stage?: Stage; notes?: string }) => api.patch<Application>(`/api/applications/${id}`, body),
    onMutate: async ({ id, stage, notes }) => {
      await qc.cancelQueries({ queryKey: ['applications'] })
      const before = qc.getQueryData<Application[]>(['applications'])
      qc.setQueryData<Application[]>(['applications'], (old) =>
        old?.map((a) => (a.id === id ? { ...a, ...(stage ? { stage, stageChangedAt: new Date().toISOString() } : {}), ...(notes !== undefined ? { notes } : {}) } : a)),
      )
      return { before }
    },
    onError: (_e, _v, ctx) => qc.setQueryData(['applications'], ctx?.before),
    onSettled: () => qc.invalidateQueries({ queryKey: ['applications'] }),
  })
}

export function useDeleteApplication() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => api.del(`/api/applications/${id}`),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['applications'] }),
  })
}
