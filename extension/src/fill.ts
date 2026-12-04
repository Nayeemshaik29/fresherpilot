import type { Autofill } from './config'

/**
 * Fills the visible, empty fields of the form on screen. Never overwrites, never touches hidden fields (a page could
 * use them to collect more than the user sees), never submits.
 */

type Field = HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement
type Key = 'fullName' | 'firstName' | 'lastName' | 'email' | 'phone' | 'currentCity' | 'linkedinUrl' | 'githubUrl'
  | 'portfolioUrl' | 'headline' | 'skills' | 'degree' | 'fieldOfStudy' | 'institution' | 'graduationYear' | 'cgpa' | 'percentage'

const AUTOCOMPLETE: Record<string, Key> = {
  name: 'fullName', 'given-name': 'firstName', 'family-name': 'lastName', email: 'email', tel: 'phone',
  'tel-national': 'phone', 'address-level2': 'currentCity',
}

/** Someone else's details, or a field that only looks like ours. */
const NOT_MINE = new RegExp('\\b(' + [
  'father', 'mother', 'parent', 'guardian', 'spouse', 'emergency', 'nominee', 'referr\\w*', 'referral', 'references?',
  'company', 'employer', 'organi[sz]ation', 'manager', 'recruiter', 'friend', 'user ?name', 'login', 'search', 'captcha',
  'password', 'otp', 'middle', 'country code', 'dial code', 'extension', 'preferred', 'desired', 'job location',
  'work location', 'alternate', 'secondary', '10th', '12th', 'ssc', 'hsc', 'intermediate', 'high school',
].join('|') + ')\\b')

/** Order matters: specific before general. */
const RULES: [Key, RegExp][] = [
  ['linkedinUrl', /\blinked ?in\b/],
  ['githubUrl', /\bgit ?hub\b/],
  ['portfolioUrl', /\b(portfolio|personal (web ?site|site)|web ?site)\b/],
  ['firstName', /\b(first|given) ?name\b|\bfname\b/],
  ['lastName', /\b(last|family) ?name\b|\bsurname\b|\blname\b/],
  ['email', /\be ?mail\b/],
  ['phone', /\b(phone|mobile|contact (no|number)|whats ?app)\b/],
  ['graduationYear', /\b(graduation|passing|passout|pass out) year\b|\byear of (graduation|passing|completion)\b/],
  ['cgpa', /\bc?gpa\b/],
  ['percentage', /\bpercentage\b/],
  ['fieldOfStudy', /\b(field of study|major|speciali[sz]ation|branch|discipline)\b/],
  ['degree', /\b(degree|highest qualification|qualification)\b/],
  ['institution', /\b(college|university|institute|institution|school)( name)?\b/],
  ['headline', /\bheadline\b/],
  ['skills', /\b(key |technical )?skills\b/],
  ['currentCity', /\b(city|current location)\b|^location$/],
  ['fullName', /\b(full|your|candidate|applicant|legal) ?name\b|^name$/],
]

const norm = (s: string | null | undefined) =>
  (s ?? '').replace(/([a-z])([A-Z])/g, '$1 $2').replace(/[_\-[\].:*/]+/g, ' ').replace(/\s+/g, ' ').trim().toLowerCase()

function labelText(el: Field): string {
  const byId = (el.getAttribute('aria-labelledby') ?? '').split(/\s+/).filter(Boolean)
    .map((id) => el.ownerDocument.getElementById(id)?.textContent ?? '').join(' ')
  const labels = [...(el.labels ?? [])].map((l) => {
    const copy = l.cloneNode(true) as HTMLElement
    copy.querySelectorAll('input,select,textarea,option').forEach((n) => n.remove())
    return copy.textContent ?? ''
  }).join(' ')
  return byId || labels
}

/** What the user sees decides first (label), then hints in the markup. Exported for tests. */
export function classify(el: Field): Key | null {
  const signals = [labelText(el), el.getAttribute('aria-label'), el.getAttribute('placeholder'), el.name, el.id]
    .map(norm).filter((s) => s && s.length <= 120)
  if (signals.some((s) => NOT_MINE.test(s))) return null
  const token = (el.getAttribute('autocomplete') ?? '').trim().toLowerCase().split(/\s+/).pop() ?? ''
  if (AUTOCOMPLETE[token]) return AUTOCOMPLETE[token]
  for (const s of signals) {
    const hit = RULES.find(([, re]) => re.test(s))
    if (hit) return hit[0]
  }
  if (el.type === 'email') return 'email'
  if (el.type === 'tel') return 'phone'
  return null
}

function values(p: Autofill): Record<Key, string | null> {
  const parts = (p.fullName ?? '').trim().split(/\s+/).filter(Boolean)
  const percent = p.score?.includes('%') ?? false
  return {
    fullName: p.fullName,
    firstName: parts[0] ?? null,
    lastName: parts.length > 1 ? parts.slice(1).join(' ') : null,
    email: p.email,
    phone: p.phone,
    currentCity: p.currentCity,
    linkedinUrl: p.linkedinUrl,
    githubUrl: p.githubUrl,
    portfolioUrl: p.portfolioUrl,
    headline: p.headline,
    skills: p.skills.length ? p.skills.join(', ') : null,
    degree: p.degree,
    fieldOfStudy: p.fieldOfStudy,
    institution: p.institution,
    graduationYear: p.graduationYear ? String(p.graduationYear) : null,
    cgpa: p.score && !percent ? p.score : null,
    percentage: p.score && percent ? p.score.replace('%', '').trim() : null,
  }
}

export function isVisible(el: Element): boolean {
  if (!el.checkVisibility({ opacityProperty: true, visibilityProperty: true, contentVisibilityAuto: true })) return false
  if (el.closest('[aria-hidden="true"], [inert]')) return false
  const r = el.getBoundingClientRect()
  // Too small to read, clipped away, or parked off the page: not something the user can review.
  if (r.width < 20 || r.height < 10 || r.right + scrollX <= 0 || r.bottom + scrollY <= 0) return false
  for (let p = el.parentElement; p && p !== document.body; p = p.parentElement) {
    const box = p.getBoundingClientRect()
    if ((box.width < 2 || box.height < 2) && getComputedStyle(p).overflow !== 'visible') return false
  }
  return true
}

const TEXT_TYPES = new Set(['text', 'email', 'tel', 'url', 'number', ''])

function setValue(el: Field, value: string) {
  // React and friends track the value through the prototype setter; assigning el.value directly is ignored by them.
  const proto = el instanceof HTMLSelectElement ? HTMLSelectElement.prototype
    : el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype
  Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
  el.dispatchEvent(new Event('change', { bubbles: true }))
  el.dispatchEvent(new Event('blur', { bubbles: false }))
}

function fitted(el: Field, key: Key, value: string): string | null {
  if (el instanceof HTMLSelectElement) {
    const want = norm(value)
    const option = [...el.options].find((o) => !o.disabled && o.value && norm(o.text) === want)
    return option?.value ?? null
  }
  let v = value
  if (key === 'phone') {
    const digits = v.replace(/\D/g, '')
    if (el.type === 'number' || (el.maxLength > 0 && el.maxLength < v.length)) v = digits.slice(-10)
  } else if (el.type === 'number' && Number.isNaN(Number(v))) {
    return null
  }
  return el.maxLength > 0 && v.length > el.maxLength ? null : v
}

export interface FillResult {
  filled: number
  /** Fields we recognised but had no value for, so the popup can suggest completing the profile. */
  missing: string[]
}

export function fillForm(p: Autofill, root: ParentNode = document, visible: (el: Element) => boolean = isVisible): FillResult {
  const data = values(p)
  const missing = new Set<string>()
  let filled = 0
  for (const el of root.querySelectorAll<Field>('input, textarea, select')) {
    if (el instanceof HTMLInputElement && !TEXT_TYPES.has(el.type)) continue
    // Custom dropdowns keep their own state; typed text there looks filled but isn't.
    if (el.getAttribute('role') === 'combobox' || el.closest('[role="search"]')) continue
    if (el.disabled || (!(el instanceof HTMLSelectElement) && el.readOnly) || el.value.trim() || !visible(el)) continue
    const key = classify(el)
    if (!key) continue
    const value = data[key]
    if (!value) {
      missing.add(key)
      continue
    }
    const v = fitted(el, key, value)
    if (v === null) continue
    setValue(el, v)
    el.style.outline = '2px solid #4f46e5'
    filled++
  }
  return { filled, missing: [...missing] }
}
