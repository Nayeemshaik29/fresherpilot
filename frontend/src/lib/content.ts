import { useQuery } from '@tanstack/react-query'

/**
 * Learning content lives in /content (repo root) and is shared with the backend. Vite bundles it into a lazy chunk that
 * the service worker precaches, so roadmaps work offline.
 */
export type ResourceType = 'docs' | 'video' | 'course' | 'practice' | 'article' | 'repo'

export interface Resource {
  title: string
  url: string
  type: ResourceType
}

export interface Step {
  id: string
  title: string
  description: string
  resources: Resource[]
}

export interface Roadmap {
  id: string
  title: string
  summary: string
  level: 'beginner' | 'intermediate' | 'advanced'
  estHours: number
  skills: string[]
  steps: Step[]
}

export const loadRoadmaps = (): Promise<Roadmap[]> => import('./roadmaps').then((m) => m.roadmaps)

export function useRoadmaps() {
  return useQuery({ queryKey: ['content', 'roadmaps'], queryFn: loadRoadmaps, staleTime: Infinity, gcTime: Infinity })
}

export function useRoadmap(id: string | undefined) {
  const all = useRoadmaps()
  return { ...all, data: all.data?.find((r) => r.id === id) }
}
