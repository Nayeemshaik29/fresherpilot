import { useQuery } from '@tanstack/react-query'
import { api } from './api'

export interface CompanySummary {
  id: string
  name: string
  careersUrl: string
  /** false: the company has no public job feed, so its counts are unknown. */
  live: boolean
  openings: number
  newToday: number
  fresher: number
  hasContacts: boolean
}

export interface CompanyOverview {
  companies: number
  openings: number
  newToday: number
  checkedAt: string | null
  items: CompanySummary[]
}

export interface Opening {
  id: number
  title: string
  location: string | null
  remote: boolean
  applyUrl: string
  fresherFriendly: boolean
  isNew: boolean
  score: number | null
  firstSeenAt: string
}

export interface CompanyDetail {
  company: CompanySummary
  openings: Opening[]
  contacts: { email: string; purpose: 'APPLY' | 'VERIFY' | 'ACCESSIBILITY'; note: string; sourceUrl: string }[]
  referral: { searches: { who: 'ALUMNI' | 'TEAM' | 'RECRUITERS' | 'CAMPUS'; url: string }[]; note: string; message: string }
}

export const useCompanies = () => useQuery({ queryKey: ['companies'], queryFn: () => api.get<CompanyOverview>('/api/companies') })

export const useCompany = (id: string) => useQuery({ queryKey: ['companies', id], queryFn: () => api.get<CompanyDetail>(`/api/companies/${id}`) })
