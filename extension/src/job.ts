export interface JobPage {
  company: string
  role: string
  url: string
}

type Json = Record<string, unknown>

function findPosting(node: unknown, depth = 0): Json | null {
  if (depth > 4 || !node || typeof node !== 'object') return null
  if (Array.isArray(node)) {
    for (const n of node) {
      const hit = findPosting(n, depth + 1)
      if (hit) return hit
    }
    return null
  }
  const o = node as Json
  if (o['@type'] === 'JobPosting' || (Array.isArray(o['@type']) && o['@type'].includes('JobPosting'))) return o
  return findPosting(o['@graph'], depth + 1)
}

const text = (v: unknown) => (typeof v === 'string' ? v.replace(/\s+/g, ' ').trim().slice(0, 200) : '')

/** Drops the fragment and ad/tracking parameters, so saving the same job twice is recognised. */
export function cleanUrl(href: string): string {
  const u = new URL(href)
  u.hash = ''
  for (const k of [...u.searchParams.keys()]) {
    if (/^(utm_|gclid$|fbclid$|trk|refid$|trackingid$|src$|sid$|xp$|px$)/i.test(k)) u.searchParams.delete(k)
  }
  return u.href.length <= 1000 ? u.href : (u.origin + u.pathname).slice(0, 1000)
}

/** Title and company of the page the user is on: structured data if present, else a guess they can edit. */
export function readJob(doc: Document = document, href = location.href): JobPage {
  for (const s of doc.querySelectorAll('script[type="application/ld+json"]')) {
    try {
      const job = findPosting(JSON.parse(s.textContent ?? ''))
      if (job) {
        const org = job.hiringOrganization
        return { role: text(job.title), company: text(typeof org === 'object' && org ? (org as Json).name : org), url: cleanUrl(href) }
      }
    } catch {
      /* broken JSON-LD is common */
    }
  }
  const heading = text(doc.querySelector('h1')?.textContent) || text(doc.querySelector('meta[property="og:title"]')?.getAttribute('content'))
  return { role: heading, company: '', url: cleanUrl(href) }
}
