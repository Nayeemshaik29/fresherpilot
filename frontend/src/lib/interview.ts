import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './api'
import { useToken } from './auth'
import type { Resource } from './content'

export interface InterviewQuestion {
  position: number
  kind: 'INTRO' | 'PROJECT' | 'TECHNICAL' | 'HR'
  topic: string | null
  question: string
  tip: string | null
  answer: string | null
  feedback: { points: { label: string; hit: boolean }[]; words: number; sample: string | null } | null
}

export interface InterviewReview {
  answered: number
  covered: number
  total: number
  revise: { topic: string; learn: { roadmapId: string | null; resources: Resource[] } }[]
  ai: { summary: string; strengths: string[]; improvements: string[] } | null
}

export interface Interview {
  id: number
  role: string | null
  company: string | null
  createdAt: string
  finished: boolean
  questions: InterviewQuestion[]
  review: InterviewReview | null
}

export interface InterviewSummary extends Pick<Interview, 'id' | 'role' | 'company' | 'createdAt' | 'finished'> {
  answered: number
  questions: number
  covered: number
  total: number
}

export function useInterviews() {
  const token = useToken()
  return useQuery({ queryKey: ['interviews'], queryFn: () => api.get<InterviewSummary[]>('/api/interviews'), enabled: Boolean(token) })
}

export const useInterview = (id: string) => useQuery({ queryKey: ['interviews', id], queryFn: () => api.get<Interview>(`/api/interviews/${id}`) })

export function useStartInterview() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (jobId: number | null) => api.post<Interview>('/api/interviews', { jobId }),
    onSuccess: (i) => {
      qc.setQueryData(['interviews', String(i.id)], i)
      void qc.invalidateQueries({ queryKey: ['interviews'], exact: true })
    },
  })
}

export function useAnswer(id: string) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ position, answer }: { position: number; answer: string }) => api.put<InterviewQuestion>(`/api/interviews/${id}/answers/${position}`, { answer }),
    onSuccess: (q) => {
      qc.setQueryData<Interview>(['interviews', id], (old) => old && { ...old, questions: old.questions.map((x) => (x.position === q.position ? q : x)) })
      void qc.invalidateQueries({ queryKey: ['interviews'], exact: true })
    },
  })
}

export function useFinishInterview(id: string) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<Interview>(`/api/interviews/${id}/finish`, {}),
    onSuccess: (i) => {
      qc.setQueryData(['interviews', id], i)
      void qc.invalidateQueries({ queryKey: ['interviews'], exact: true })
    },
  })
}

export function useDeleteInterview() {
  const qc = useQueryClient()
  return useMutation({ mutationFn: (id: number) => api.del(`/api/interviews/${id}`), onSuccess: () => qc.invalidateQueries({ queryKey: ['interviews'], exact: true }) })
}
