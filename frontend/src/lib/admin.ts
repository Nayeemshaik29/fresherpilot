import { useQuery } from '@tanstack/react-query'
import { api } from './api'
import { useToken } from './auth'
import { DEMO } from './demo'

export interface Totals {
  users: number; newLast7Days: number; newLast30Days: number; activeToday: number; active7Days: number; active30Days: number
  returning30Days: number; proUsers: number; profilesConfirmed: number; usersWithApplications: number; usersApplied: number; usersInterviewed: number
}
export interface Count { label: string; count: number }
export interface DayPoint { day: string; signups: number; active: number }
export interface RecentApplication { name: string; company: string; role: string; stage: string; at: string }
export interface Overview {
  totals: Totals
  days: DayPoint[]
  activeDaysSpread: Count[]
  cities: Count[]
  usersWithoutCity: number
  stages: Count[]
  topCompanies: Count[]
  recentApplications: RecentApplication[]
  actions: Count[]
  avgMinutesPerActiveDay: number
  timeTrackingSince: string | null
}
export interface UserRow {
  id: string; name: string | null; email: string; joinedAt: string; lastActiveAt: string | null; activeDays: number; minutes: number
  visits: number; city: string | null; applications: number; applied: number; pro: boolean
}
export interface UserDetail {
  user: UserRow
  applications: { company: string; role: string; stage: string; updatedAt: string }[]
  recentActions: { action: string; at: string }[]
  usage: { day: string; minutes: number; visits: number }[]
  interviews: number; learningSteps: number; jobsSaved: number
}

/** Owner only. A 404 means "not the owner": the page shows Not found and never retries. */
export function useOverview() {
  const token = useToken()
  return useQuery({ queryKey: ['admin', 'overview'], queryFn: () => api.get<Overview>('/api/admin/overview'), enabled: Boolean(token) && !DEMO, retry: false })
}

export function useAdminUsers(enabled: boolean) {
  return useQuery({ queryKey: ['admin', 'users'], queryFn: () => api.get<UserRow[]>('/api/admin/users'), enabled, retry: false })
}

export function useUserDetail(id: string | null) {
  return useQuery({ queryKey: ['admin', 'user', id], queryFn: () => api.get<UserDetail>(`/api/admin/users/${id}`), enabled: id !== null, retry: false })
}

/** Time as "1h 05m" / "12m" / "–" when nothing has been measured. */
export function fmtMinutes(m: number): string {
  if (m <= 0) return '–'
  return m >= 60 ? `${Math.floor(m / 60)}h ${String(m % 60).padStart(2, '0')}m` : `${m}m`
}

const csvCell = (v: string | number | boolean | null) => `"${String(v ?? '').replace(/"/g, '""').replace(/^([=+\-@])/, "'$1")}"`

/** The table as CSV. Cells starting with = + - @ are prefixed so a spreadsheet never runs them as formulas. */
export function usersCsv(rows: UserRow[]): string {
  const head = ['Name', 'Email', 'City', 'Joined', 'Last active', 'Active days', 'Minutes (est.)', 'Visits', 'Applications', 'Applied', 'Pro']
  const lines = rows.map((r) => [r.name, r.email, r.city, r.joinedAt, r.lastActiveAt, r.activeDays, r.minutes, r.visits, r.applications, r.applied, r.pro].map(csvCell).join(','))
  return [head.map(csvCell).join(','), ...lines].join('\n')
}
