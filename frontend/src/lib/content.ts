import { useQuery } from '@tanstack/react-query'

/**
 * Learning content lives in /content (repo root) and is shared with the backend. Vite bundles it into lazy chunks that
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

const roadmapModules = import.meta.glob<{ default: Roadmap }>('../../../content/roadmaps/*.json')

export async function loadRoadmaps(): Promise<Roadmap[]> {
  const all = await Promise.all(Object.values(roadmapModules).map((load) => load().then((m) => m.default)))
  return all.sort((a, b) => a.title.localeCompare(b.title))
}

export function useRoadmaps() {
  return useQuery({ queryKey: ['content', 'roadmaps'], queryFn: loadRoadmaps, staleTime: Infinity, gcTime: Infinity })
}

export function useRoadmap(id: string | undefined) {
  const all = useRoadmaps()
  return { ...all, data: all.data?.find((r) => r.id === id) }
}
