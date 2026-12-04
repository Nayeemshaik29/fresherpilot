import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Autofill } from '../src/config'
import { fillForm } from '../src/fill'
import { cleanUrl, readJob } from '../src/job'
import { isNaukriProfile, refreshHeadline } from '../src/naukri'

const profile: Autofill = {
  fullName: 'Asha R Rao', email: 'asha@example.com', phone: '+91 98765 43210', currentCity: 'Hyderabad',
  linkedinUrl: 'https://www.linkedin.com/in/asha', githubUrl: null, portfolioUrl: null, headline: 'Java fresher',
  skills: ['Java', 'Spring Boot'], degree: 'B.Tech', fieldOfStudy: 'CSE', institution: 'JNTU', graduationYear: 2025, score: '8.1',
}
const shown = () => true
const fill = (html: string, p = profile) => {
  document.body.innerHTML = html
  return fillForm(p, document, shown)
}
const val = (id: string) => (document.getElementById(id) as HTMLInputElement).value

describe('fillForm', () => {
  it('reads labels, wrapping labels, aria, placeholders, names and autocomplete', () => {
    const r = fill(`
      <label for="a">First Name *</label><input id="a">
      <label>Last name <input id="b"></label>
      <input id="c" name="candidateEmail">
      <input id="d" placeholder="Mobile number">
      <span id="l">LinkedIn Profile</span><input id="e" aria-labelledby="l">
      <input id="f" autocomplete="section-x address-level2">
      <label for="g">Key skills</label><textarea id="g"></textarea>
      <label for="h">Year of passing</label><select id="h"><option value="">Select</option><option value="y25">2025</option></select>
      <label for="i">CGPA</label><input id="i"><label for="j">Percentage</label><input id="j">
      <label for="k">Full name</label><input id="k">`)
    expect(['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k'].map(val)).toEqual([
      'Asha', 'R Rao', 'asha@example.com', '+91 98765 43210', 'https://www.linkedin.com/in/asha', 'Hyderabad',
      'Java, Spring Boot', 'y25', '8.1', '', 'Asha R Rao'])
    expect(r.filled).toBe(10)
  })

  it("leaves other people's details, look-alike fields and custom dropdowns empty", () => {
    const r = fill(`
      <label for="a">Father's name</label><input id="a"><label for="b">Company name</label><input id="b">
      <label for="c">Emergency contact number</label><input id="c"><label for="d">Referrer email</label><input id="d" type="email">
      <label for="e">Preferred city</label><input id="e"><input id="f" name="username"><input id="g" type="password" name="email">
      <label for="h">City</label><input id="h" role="combobox"><label for="i">12th percentage</label><input id="i">
      <label for="j">Middle name</label><input id="j"><input id="k" type="hidden" name="email"><input id="l" type="search" name="city">
      <label for="m">Employer's city</label><input id="m" autocomplete="address-level2">`)
    expect(r.filled).toBe(0)
    expect([...document.querySelectorAll('input')].map((i) => i.value).join('')).toBe('')
  })

  it('never overwrites, skips hidden fields, and never submits or clicks', () => {
    const submit = vi.fn((e: Event) => e.preventDefault())
    const click = vi.fn()
    document.body.innerHTML = '<form><input id="a" name="email" value="mine@x.com"><input id="b" name="phone"><input id="c" name="full_name"><button>Apply</button></form>'
    document.querySelector('form')!.addEventListener('submit', submit)
    document.querySelector('button')!.addEventListener('click', click)
    fillForm(profile, document, (el) => el.id !== 'b')
    expect([val('a'), val('b'), val('c')]).toEqual(['mine@x.com', '', 'Asha R Rao'])
    expect(submit).not.toHaveBeenCalled()
    expect(click).not.toHaveBeenCalled()
  })

  it('fits phone numbers into 10-digit fields and skips values that do not fit', () => {
    fill('<input id="a" name="mobile" maxlength="10"><input id="b" name="phone" type="number"><input id="c" name="headline" maxlength="5">')
    expect([val('a'), val('b'), val('c')]).toEqual(['9876543210', '9876543210', ''])
  })

  it('fires the events frameworks listen to, and reports what the profile lacks', () => {
    document.body.innerHTML = '<input id="a" name="email"><input id="b" name="github">'
    const seen: string[] = []
    for (const t of ['input', 'change']) document.addEventListener(t, () => seen.push(t), { once: true })
    expect(fillForm(profile, document, shown)).toEqual({ filled: 1, missing: ['githubUrl'] })
    expect(seen).toEqual(['input', 'change'])
  })
})

describe('readJob', () => {
  it('prefers JobPosting structured data, even inside @graph and next to broken JSON', () => {
    document.body.innerHTML = `<h1>Careers</h1><script type="application/ld+json">{oops</script>
      <script type="application/ld+json">{"@graph":[{"@type":"WebPage"},{"@type":"JobPosting","title":" Java  Developer ","hiringOrganization":{"name":"Acme"}}]}</script>`
    expect(readJob(document, 'https://x.com/j/1?gh_jid=7&utm_source=a#top')).toEqual({ role: 'Java Developer', company: 'Acme', url: 'https://x.com/j/1?gh_jid=7' })
  })

  it('falls back to the heading and leaves the company for the user', () => {
    document.body.innerHTML = '<h1>QA Engineer</h1>'
    expect(readJob(document, 'https://x.com/a')).toEqual({ role: 'QA Engineer', company: '', url: 'https://x.com/a' })
  })

  it('keeps URLs within what the server stores', () => {
    expect(cleanUrl(`https://x.com/a?q=${'z'.repeat(1200)}`)).toBe('https://x.com/a')
  })
})

describe('Naukri refresh', () => {
  /** Our assumption of the page shape; the real page needs a login, so this is not a recording of it. */
  const setup = (text: string, buttons = '<button type="button" id="save">Save</button>') => {
    document.body.innerHTML = '<div><span>Resume headline</span><span class="edit icon" id="edit">e</span></div><div id="slot"></div>'
    const saved = vi.fn(() => { document.getElementById('slot')!.innerHTML = '' })
    document.getElementById('edit')!.addEventListener('click', () => {
      document.getElementById('slot')!.innerHTML = `<form><textarea>${text}</textarea>${buttons}</form>`
      document.getElementById('save')?.addEventListener('click', saved)
    })
    return saved
  }
  beforeEach(() => void (document.body.innerHTML = ''))

  it('re-saves the headline unchanged, once', async () => {
    const saved = setup('Java fresher')
    expect(await refreshHeadline(shown, 300)).toBe('done')
    expect(saved).toHaveBeenCalledTimes(1)
  })

  it('never saves an empty headline, and gives up when the page looks different', async () => {
    const saved = setup('')
    expect(await refreshHeadline(shown, 150)).toBe('manual')
    expect(saved).not.toHaveBeenCalled()
    setup('Java fresher', '<button type="button">Delete</button>')
    expect(await refreshHeadline(shown, 150)).toBe('manual')
    document.body.innerHTML = '<p>Nothing here</p>'
    expect(await refreshHeadline(shown, 150)).toBe('manual')
  })

  it('only recognises the real profile page', () => {
    expect(isNaukriProfile('https://www.naukri.com/mnjuser/profile?id=')).toBe(true)
    for (const u of ['https://www.naukri.com.evil.com/mnjuser/profile', 'http://www.naukri.com/mnjuser/profile', 'https://www.naukri.com/', undefined]) {
      expect(isNaukriProfile(u)).toBe(false)
    }
  })
})
