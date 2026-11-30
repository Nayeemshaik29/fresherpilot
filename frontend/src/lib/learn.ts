import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, type ProfileView } from './api'
import { useToken } from './auth'
import type { Resource } from './content'

export interface Streak {
  current: number
  longest: number
  activeToday: boolean
}

export interface RoadmapProgress {
  roadmapId: string
  startedAt: string
  completedSteps: string[]
  totalSteps: number
  done: boolean
}

export interface Progress {
  streak: Streak
  roadmaps: RoadmapProgress[]
  today: { roadmapId: string; stepId: string } | null
}

export interface SkillGap {
  skill: string
  jobs: number
  percent: number
  learn: { roadmapId: string | null; resources: Resource[] }
}

export interface SkillGapReport {
  state: 'NO_MATCHES' | 'NOT_ENOUGH_DATA' | 'READY'
  matchedJobs: number
  gaps: SkillGap[]
  strengths: { skill: string; jobs: number; percent: number }[]
}

export function useProgress() {
  const token = useToken()
  return useQuery({ queryKey: ['learn', 'progress'], queryFn: () => api.get<Progress>('/api/learn/progress'), enabled: Boolean(token) })
}

export function useSkillGaps(enabled = true) {
  const token = useToken()
  return useQuery({
    queryKey: ['learn', 'gaps'],
    queryFn: () => api.get<SkillGapReport>('/api/skills/gaps'),
    enabled: Boolean(token) && enabled,
  })
}

export function useStartRoadmap() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (roadmapId: string) => api.post<Progress>(`/api/learn/roadmaps/${roadmapId}/start`, {}),
    onSuccess: (p) => qc.setQueryData(['learn', 'progress'], p),
  })
}

export function useSetStep() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ roadmapId, stepId, done }: { roadmapId: string; stepId: string; done: boolean }) =>
      api.put<Progress>(`/api/learn/roadmaps/${roadmapId}/steps/${stepId}`, { done }),
    onSuccess: (p) => qc.setQueryData(['learn', 'progress'], p),
  })
}

/** "I know this": adds the skill to the profile, then gaps and jobs refresh (matching re-runs on the server). */
export function useAddSkill() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (skill: string) => api.post<ProfileView>('/api/profile/skills', { skill }),
    onSuccess: (view) => {
      qc.setQueryData(['profile'], view)
      void qc.invalidateQueries({ queryKey: ['learn', 'gaps'] })
      void qc.invalidateQueries({ queryKey: ['jobs'] })
    },
  })
}

export function progressFor(progress: Progress | undefined, roadmapId: string) {
  return progress?.roadmaps.find((r) => r.roadmapId === roadmapId)
}
