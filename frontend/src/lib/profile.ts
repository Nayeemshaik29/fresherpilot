import type { Education, Experience, ProfileData, Project } from './api'

export const emptyProject = (): Project => ({ name: '', description: null, techStack: [], url: null })
export const emptyEducation = (): Education => ({ degree: null, field: null, institution: null, startYear: null, endYear: null, score: null })
export const emptyExperience = (): Experience => ({ title: null, company: null, duration: null, summary: null })

export const emptyProfile = (): ProfileData => ({
  fullName: null,
  headline: null,
  experienceLevel: 'FRESHER',
  skills: [],
  targetRoles: [],
  preferredCities: [],
  projects: [],
  education: [],
  experience: [],
})

/** Trims text, turns blanks into null and drops empty list rows before sending. */
export function cleanProfile(p: ProfileData): ProfileData {
  const s = (v: string | null) => (v && v.trim() ? v.trim() : null)
  const year = (v: number | null) => (v && v >= 1980 && v <= 2040 ? v : null)
  return {
    ...p,
    fullName: s(p.fullName),
    headline: s(p.headline),
    projects: p.projects
      .map((x) => ({ ...x, name: x.name.trim(), description: s(x.description), url: s(x.url) }))
      .filter((x) => x.name),
    education: p.education
      .map((e) => ({ degree: s(e.degree), field: s(e.field), institution: s(e.institution), startYear: year(e.startYear), endYear: year(e.endYear), score: s(e.score) }))
      .filter((e) => e.degree || e.institution),
    experience: p.experience
      .map((x) => ({ title: s(x.title), company: s(x.company), duration: s(x.duration), summary: s(x.summary) }))
      .filter((x) => x.title || x.company),
  }
}

export const MAX_RESUME_BYTES = 2 * 1024 * 1024

/** Client-side checks mirror the server's so users get instant feedback; the server re-checks everything. */
export function validateResume(file: File): string | null {
  const isPdf = file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf')
  if (!isPdf) return 'not_pdf'
  if (file.size > MAX_RESUME_BYTES) return 'file_too_large'
  return null
}
