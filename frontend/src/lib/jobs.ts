import { useInfiniteQuery, useMutation, useQuery, useQueryClient, type InfiniteData } from '@tanstack/react-query'
import { api, type JobCard, type JobDetail, type JobFeed, type JobFilter, type JobStatus } from './api'

const PAGE = 20

export function useJobFeed(filter: JobFilter) {
  return useInfiniteQuery({
    queryKey: ['jobs', filter],
    queryFn: ({ pageParam }) => api.get<JobFeed>(`/api/jobs/feed?filter=${filter}&page=${pageParam}&size=${PAGE}`),
    initialPageParam: 0,
    getNextPageParam: (last, pages) => (last.hasMore ? pages.length : undefined),
    // While matching runs in the background, poll until results land.
    refetchInterval: (q) => (q.state.data?.pages[0]?.state === 'MATCHING' ? 5000 : false),
  })
}

export function useTopJobs(enabled: boolean) {
  return useQuery({
    queryKey: ['jobs', 'top'],
    queryFn: () => api.get<JobFeed>('/api/jobs/feed?filter=all&page=0&size=5'),
    enabled,
    refetchInterval: (q) => (q.state.data?.state === 'MATCHING' ? 5000 : false),
  })
}

export function useJobDetail(id: number, enabled: boolean) {
  return useQuery({ queryKey: ['job', id], queryFn: () => api.get<JobDetail>(`/api/jobs/${id}`), enabled })
}

/** Optimistic save/hide: the card updates (or disappears) instantly, and rolls back on error. */
export function useSetJobStatus() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ id, status }: { id: number; status: JobStatus }) => api.put<JobCard>(`/api/jobs/${id}/status`, { status }),
    onMutate: async ({ id, status }) => {
      await qc.cancelQueries({ queryKey: ['jobs'] })
      const snapshot = qc.getQueriesData({ queryKey: ['jobs'] })
      qc.setQueriesData<InfiniteData<JobFeed> | JobFeed>({ queryKey: ['jobs'] }, (old) => {
        if (!old) return old
        const patch = (feed: JobFeed): JobFeed => ({
          ...feed,
          items: feed.items
            .map((j) => (j.id === id ? { ...j, status } : j))
            .filter((j) => status !== 'HIDDEN' || j.id !== id),
        })
        return 'pages' in old ? { ...old, pages: old.pages.map(patch) } : patch(old)
      })
      return { snapshot }
    },
    onError: (_e, _v, ctx) => ctx?.snapshot.forEach(([key, data]) => qc.setQueryData(key, data)),
    // Saving also puts the job on the application board (server side).
    onSettled: () => Promise.all([qc.invalidateQueries({ queryKey: ['jobs'] }), qc.invalidateQueries({ queryKey: ['applications'] })]),
  })
}

export function useRefreshMatches() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<void>('/api/jobs/refresh', {}),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['jobs'] }),
  })
}

/** "3 days ago" in the user's language. */
export function timeAgo(iso: string | null, lang = 'en', now = Date.now()): string | null {
  if (!iso) return null
  const diff = (new Date(iso).getTime() - now) / 1000
  const rtf = new Intl.RelativeTimeFormat(lang, { numeric: 'auto' })
  const units: [Intl.RelativeTimeFormatUnit, number][] = [['day', 86400], ['hour', 3600], ['minute', 60]]
  for (const [unit, secs] of units) {
    if (Math.abs(diff) >= secs) return rtf.format(Math.round(diff / secs), unit)
  }
  return rtf.format(0, 'minute')
}
