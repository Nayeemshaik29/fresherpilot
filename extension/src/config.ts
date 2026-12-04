declare const __WEB_ORIGIN__: string
declare const __API_ORIGIN__: string

export const WEB = __WEB_ORIGIN__
export const API = __API_ORIGIN__
export const NAUKRI_PROFILE = 'https://www.naukri.com/mnjuser/profile'
export const DAY_MS = 24 * 60 * 60 * 1000
/** Remind when the Naukri profile hasn't been refreshed for this long. */
export const REMIND_AFTER_MS = 3 * DAY_MS

export interface Stored {
  token?: string
  naukriReminder?: boolean
  naukriRefreshedAt?: number
}

export interface Autofill {
  fullName: string | null
  email: string
  phone: string | null
  currentCity: string | null
  linkedinUrl: string | null
  githubUrl: string | null
  portfolioUrl: string | null
  headline: string | null
  skills: string[]
  degree: string | null
  fieldOfStudy: string | null
  institution: string | null
  graduationYear: number | null
  score: string | null
}
