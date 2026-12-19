/**
 * Small copies of the server's rules, used only by the offline demo app. The server versions are the real ones:
 * MatchScorer, ScamDetector, AnswerChecker, InterviewPlanner, HeuristicResumeParser.
 */
import type { JobCard, ProfileData } from '@/lib/api'

export interface SnapJob { id: number; title: string; company: string; companyId: string; location: string | null; remote: boolean; applyUrl: string; salary: string | null; postedAt: string | null; fresher: boolean; isNew: boolean; firstSeenAt: string; skills: string[]; minYears: number | null }

const SENIOR = /\b(senior|sr\.?|lead|staff|principal|manager|head|director|architect|vp|avp|chief)\b/i
const ROLE_STOP = new Set(['developer', 'engineer', 'software', 'junior', 'senior', 'intern', 'fresher', 'trainee', 'associate', 'the', 'and', 'for'])
const GENERIC = new Set(['data structures & algorithms', 'oop', 'agile', 'git', 'github', 'excel', 'jira', 'postman', 'linux', 'dbms', 'operating systems', 'computer networks', 'system design', 'ci/cd'])

export function matchJob(p: ProfileData, j: SnapJob, cities: Record<string, string[]>): Pick<JobCard, 'score' | 'matchedSkills' | 'missingSkills' | 'reason'> | null {
  const early = p.experienceLevel !== 'EXPERIENCED'
  if (early && ((j.minYears ?? 0) >= 3 || (!j.fresher && SENIOR.test(j.title)))) return null
  const mine = new Set(p.skills.map((s) => s.toLowerCase()))
  const matched = j.skills.filter((s) => mine.has(s.toLowerCase()))
  const missing = j.skills.filter((s) => !mine.has(s.toLowerCase())).slice(0, 5)
  const role = p.targetRoles.find((r) => r.toLowerCase().split(/[^a-z0-9+#.]+/).some((w) => w.length >= 2 && !ROLE_STOP.has(w) && j.title.toLowerCase().includes(w)))
  if (!role && !matched.some((s) => !GENERIC.has(s.toLowerCase()))) return null
  const loc = (j.location ?? '').toLowerCase()
  const city = p.preferredCities.find((c) => c !== 'Remote' && (cities[c] ?? [c.toLowerCase()]).some((x) => loc.includes(x)))
  const skill = j.skills.length ? Math.min(1, matched.length / Math.max(3, Math.min(j.skills.length, 6))) : 0.3
  const place = j.remote || city ? 1 : p.preferredCities.length ? 0 : 0.5
  const fresh = !early ? 0.6 : j.fresher ? 1 : j.minYears === null ? 0.4 : 0
  const parts = [matched.length && `Uses ${matched.slice(0, 3).join(', ')}`, j.fresher && 'Fresher-friendly', j.remote ? 'Remote' : city && `In ${city}`, role && `Fits your goal: ${role}`].filter(Boolean)
  return { score: Math.round((0.5 * skill + 0.2 * (role ? 1 : 0) + 0.12 * place + 0.18 * fresh) * 100), matchedSkills: matched, missingSkills: missing, reason: parts.join(' · ') || 'Related to your profile' }
}

const FREE_MAIL = /@(gmail|googlemail|yahoo|outlook|hotmail|live|rediffmail|icloud|proton|protonmail|aol|zoho|yandex|mail|gmx)\.(com|in|co\.in|me)\b/i
// An invitation to carry on in a chat app; merely naming the app must not match.
const MESSENGER_INVITE = new RegExp([
  /\b(?:wa\.me|t\.me)\/[\w+]/,
  /\bjoin\s+(?:(?:our|the|this|my|a)\s+)?(?:(?:official|hr|recruitment|hiring|company|interview|placement|job)\s+){0,2}(?:whats\s?app|telegram)\s+(?:group|channel)\b/,
  /\bjoin\s+(?:us|(?:(?:our|the|this)\s+)?(?:group|channel))\s+(?:on|in)\s+(?:whats\s?app|telegram)\b/,
  /\b(?:message|msg|text|ping|contact|dm|whats\s?app|reach(?:\s+out\s+to)?|chat\s+with|connect\s+with)\s+(?:me|us|(?:(?:our|the)\s+)?(?:hr|recruiter|manager|hiring\s+(?:manager|team))(?:\s+(?:manager|team|executive))?)\s+(?:on|via|at|over|through|in)\s+(?:whats\s?app|telegram)\b/,
  /\b(?:send|share|submit|forward)\s+(?:(?:me|us)\s+)?your\s+(?:resume|cv|details|documents?|profile)\s+(?:on|via|to|over|through)\s+(?:(?:our|my)\s+)?(?:whats\s?app|telegram)\b/,
  /\b(?:interview|next\s+round)\s+(?:will\s+be|is)\s+(?:conducted|held|taken|done)\s+(?:on|via|over|through)\s+(?:whats\s?app|telegram)\b/,
].map((r) => r.source).join('|'), 'i')
const SCAM: [RegExp, number, string][] = [
  [/\b(registration|security|training|processing|joining|onboarding|verification|refundable|interview|document(ation)?)\s+(fees?|deposit|charges?|amount)\b|\b(pay|deposit|transfer)\b[^.\n]{0,40}(₹|rs\.?|inr|rupees)\s*\d|(₹|rs\.?|inr)\s*\d[\d,]*[^.\n]{0,40}\b(fee|deposit|refundable|pay)\b|\blaptop\s+(deposit|security)\b|\b(upi|gpay|google pay|phonepe|paytm)\b[^.\n]{0,40}\b(pay|send|transfer|id)\b/i, 3, 'Asks you to pay money (a fee or deposit). Real employers never charge freshers to apply or join.'],
  [/\b(aadhaa?r|pan card|bank account (number|details)|account number|ifsc|otp|password|cvv|debit card|credit card)\b/i, 2, 'Asks for Aadhaar, PAN, bank details, OTP or passwords. Never share these over email.'],
  [/\b(without (any )?interview|no interview|direct (selection|joining)|guaranteed (job|placement)|100% (job|placement)|selected for the (post|position) without)\b/i, 2, 'Promises a job without an interview.'],
  [/\b(within (24|48) hours|immediately|urgent(ly)?|limited (seats|slots)|last date (is )?today|offer (will )?expire)\b/i, 1, 'Pushes you to act urgently.'],
  [/\b(bit\.ly|tinyurl\.com|t\.co|cutt\.ly|rb\.gy|is\.gd|shorturl\.at)\//i, 1, 'Uses a shortened link that hides where it goes.'],
]

export function checkScam(from: string, subject: string, body: string) {
  const text = `${subject}\n${body}`
  let score = 0
  const reasons: string[] = []
  const hit = (points: number, why: string) => { score += points; reasons.push(why) }
  for (const [re, points, why] of SCAM) if (re.test(text)) hit(points, why)
  if (MESSENGER_INVITE.test(text) || (/\b(whats\s?app|wa\.me|telegram|t\.me)\b/i.test(text) && /(\+?91[\s-]?)?\b[6-9]\d{4}[\s-]?\d{5}\b/.test(text))) hit(2, 'Wants to move the conversation to WhatsApp or Telegram.')
  const free = from.match(FREE_MAIL)
  if (free && /\b(hr|human resources?|recruit(er|ment|ing)|talent|hiring|placement)\b/i.test(`${from} ${text}`)) hit(2, `Claims to be a company HR/recruiter but writes from a free email address (${free[0].slice(1).toLowerCase()}).`)
  return { risk: score >= 5 ? 'HIGH' : score >= 3 ? 'MEDIUM' : score >= 1 ? 'LOW' : 'NONE', score, reasons } as const
}

const norm = (s: string) => s.toLowerCase().replace(/[^\p{L}\p{N}+#]+/gu, ' ').trim()
export interface Point { label: string; any: string[] }

export function checkAnswer(points: Point[], answer: string) {
  const text = ` ${norm(answer)} `
  return points.map((p) => ({
    label: p.label,
    hit: p.any.some((k) => {
      if (k === '#') return /\d/.test(text)
      const w = norm(k)
      return w !== '' && text.includes(` ${w}${w.length - w.lastIndexOf(' ') - 1 <= 3 ? ' ' : ''}`)
    }),
  }))
}

/** Words of a skill or city found in resume text, using the same spellings as the server. */
export function findNames(text: string, names: Record<string, string[]>) {
  const lower = text.toLowerCase()
  const esc = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return Object.entries(names).filter(([, spellings]) => spellings.some((s) => new RegExp(`(?<![a-z0-9+#.])${esc(s)}(?![a-z0-9+#])`).test(lower))).map(([name]) => name)
}

export function parseResume(text: string, skills: Record<string, string[]>, cities: Record<string, string[]>): ProfileData {
  const lines = text.split('\n').map((l) => l.trim()).filter(Boolean)
  const name = lines.slice(0, 5).find((l) => /^[\p{L}][\p{L}.' -]{2,50}$/u.test(l) && l.split(/\s+/).length <= 5 && !/resume|curriculum/i.test(l)) ?? null
  const education = lines.flatMap((l) => {
    const d = l.match(/\b(B\.?\s?Tech|B\.?E\.?|M\.?\s?Tech|BCA|MCA|B\.?\s?Sc|M\.?\s?Sc|B\.?\s?Com|MBA|Diploma|Bachelor of [A-Za-z ]+|Master of [A-Za-z ]+)(?![a-z])/i)
    const y = l.match(/((?:19|20)\d{2})\s*(?:-|–|to)+\s*((?:19|20)\d{2}|present)/i)
    return d ? [{ degree: d[1].trim(), field: null, institution: null, startYear: y ? Number(y[1]) : null, endYear: y && /\d/.test(y[2]) ? Number(y[2]) : null, score: null }] : []
  }).slice(0, 4)
  return { fullName: name, headline: null, experienceLevel: /intern/i.test(text) ? 'INTERN' : 'FRESHER', skills: findNames(text, skills), targetRoles: [], preferredCities: findNames(text, cities), projects: [], education, experience: [] }
}
