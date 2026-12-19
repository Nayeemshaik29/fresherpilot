import { getToken, setToken } from './auth'
import { send } from './demo'

/** Base URL is empty in dev (Vite proxies /api) and set via VITE_API_BASE_URL in production builds. */
export const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? ''

export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.status = status
    this.code = code
  }
}

/** Render's free tier can take about a minute to wake up; after this long we stop spinning and say so. */
export const REQUEST_TIMEOUT_MS = 90_000

async function request<T>(method: string, path: string, body?: BodyInit, json = true): Promise<T> {
  const headers: Record<string, string> = {}
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined && json) headers['Content-Type'] = 'application/json'
  let res: Response
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS)
  try {
    res = await send(`${API_BASE}${path}`, path, { method, headers, body, signal: controller.signal })
  } catch {
    if (controller.signal.aborted) throw new ApiError(0, 'timeout', 'This is taking too long. Please try again in a moment.')
    throw new ApiError(0, 'network', 'You seem to be offline. Check your connection and try again.')
  } finally {
    clearTimeout(timer)
  }
  if (res.status === 401 && token) setToken(null)
  if (!res.ok) {
    let code = 'server_error'
    let message = 'Something went wrong. Please try again.'
    try {
      const problem = (await res.json()) as { code?: string; detail?: string }
      code = problem.code ?? code
      message = problem.detail ?? message
    } catch {
      /* not JSON */
    }
    if (res.status === 401) code = 'unauthorized'
    // Privacy notice not (or no longer) accepted: the server refuses everything until it is.
    if (code === 'privacy_consent_required' && !window.location.pathname.startsWith('/consent')) window.location.assign('/consent')
    throw new ApiError(res.status, code, message)
  }
  if (res.status === 204 || res.status === 202) return undefined as T
  return (await res.json()) as T
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, data: unknown) => request<T>('POST', path, JSON.stringify(data)),
  put: <T>(path: string, data: unknown) => request<T>('PUT', path, JSON.stringify(data)),
  patch: <T>(path: string, data: unknown) => request<T>('PATCH', path, JSON.stringify(data)),
  upload: <T>(path: string, form: FormData) => request<T>('POST', path, form, false),
  del: (path: string, data?: unknown) => request<void>('DELETE', path, data === undefined ? undefined : JSON.stringify(data)),
}

/** Kept for existing callers. */
export const apiGet = api.get

export const googleSignInUrl = `${API_BASE}/oauth2/authorization/google`

export interface Health {
  status: string
  version: string
  time: string
}

export interface Providers {
  google: boolean
  devLogin: boolean
}

export type ProfileStatus = 'NONE' | 'DRAFT' | 'CONFIRMED'

export interface Me {
  id: string
  email: string
  name: string | null
  avatarUrl: string | null
  aiConsent: boolean
  profileStatus: ProfileStatus
  consentRequired: boolean
  privacyVersion: string
}

export interface Project {
  name: string
  description: string | null
  techStack: string[]
  url: string | null
}

export interface Education {
  degree: string | null
  field: string | null
  institution: string | null
  startYear: number | null
  endYear: number | null
  score: string | null
}

export interface Experience {
  title: string | null
  company: string | null
  duration: string | null
  summary: string | null
}

export type ExperienceLevel = 'FRESHER' | 'INTERN' | 'EXPERIENCED'

export interface ProfileData {
  fullName: string | null
  headline: string | null
  experienceLevel: ExperienceLevel
  skills: string[]
  targetRoles: string[]
  preferredCities: string[]
  projects: Project[]
  education: Education[]
  experience: Experience[]
}

export type JobStatus = 'NEW' | 'SAVED' | 'HIDDEN'
export type JobFilter = 'all' | 'saved' | 'remote' | 'cities'

export interface JobCard {
  id: number
  title: string
  company: string
  location: string | null
  remote: boolean
  applyUrl: string
  source: string
  sourceLabel: string
  salary: string | null
  postedAt: string | null
  fresherFriendly: boolean
  score: number
  matchedSkills: string[]
  missingSkills: string[]
  reason: string
  status: JobStatus
}

export interface JobFeed {
  state: 'NO_PROFILE' | 'MATCHING' | 'READY'
  items: JobCard[]
  hasMore: boolean
  matchedAt: string | null
}

export interface JobDetail {
  job: JobCard
  description: string | null
}

export interface ProfileView {
  profile: ProfileData
  status: Exclude<ProfileStatus, 'NONE'>
  parsedBy: 'gemini' | 'groq' | 'basic' | null
  updatedAt: string
}
