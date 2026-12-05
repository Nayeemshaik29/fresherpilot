// Who is testing, on which phone, and what they want. Each `play` follows one person's goal by what is written on screen.
const RESUME = new URL('../e2e/fixtures/resume.pdf', import.meta.url).pathname
const email = (who) => `tester-${who}-${Date.now()}@example.com`

async function signIn({ page, look, tap }, who, name) {
  await look('landing', 'Landing page')
  await tap(page.getByRole('link', { name: 'Sign in' }))
  await page.locator('#dev-email').fill(email(who))
  await page.locator('#dev-name').fill(name)
  await look('signin', 'Sign in')
  await tap('Sign in (dev)')
  await page.getByRole('heading', { name: 'Before we start' }).waitFor()
  await look('consent', 'Privacy consent')
  for (const box of await page.getByRole('checkbox').all()) await tap(box, 'Tick the box')
  await tap('Agree and continue')
}
const PROFILE = {
  fullName: 'Tester', headline: 'Java backend developer (fresher)', experienceLevel: 'FRESHER', skills: ['Java', 'Spring Boot', 'MySQL', 'React', 'Git'],
  targetRoles: ['Java Developer'], preferredCities: ['Bengaluru', 'Hyderabad'], experience: [],
  projects: [{ name: 'Smart Library', description: 'Book lending for our college', techStack: ['Spring Boot', 'MySQL'], url: '' }],
  education: [{ degree: 'B.Tech', field: 'Computer Science and Engineering', institution: 'Jawaharlal Nehru Technological University Hyderabad', startYear: 2021, endYear: 2025, score: '8.4' }],
}
/** For testers whose goal isn't the sign-up: they arrive with a saved profile. */
async function withProfile(kit, who, name) {
  await signIn(kit, who, name)
  await kit.page.getByRole('heading', { name: 'Upload your resume' }).waitFor()
  await kit.api('/api/profile', { method: 'PUT', body: JSON.stringify({ ...PROFILE, fullName: name }) })
  await kit.page.goto(kit.web)
  await kit.page.getByRole('heading', { name: 'Today', exact: true }).waitFor()
}
const nav = (page, name) => page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name })

export const testers = [
  {
    id: 'priya', name: 'Priya', color: '#1c7a6d', phone: 'Pixel 7', device: 'Pixel 7', details: 'Normal text, light mode',
    goal: 'New here. Wants to upload a resume and apply for a first job.',
    async play(kit) {
      const { page, look, tap } = kit
      await signIn(kit, 'priya', 'Priya Sharma')
      await page.getByRole('heading', { name: 'Upload your resume' }).waitFor()
      await look('upload', 'Upload resume')
      await page.locator('#resume-file').setInputFiles(RESUME)
      await tap(page.getByRole('checkbox'), 'Agree')
      await tap('Read my resume')
      await page.getByRole('heading', { name: 'Check your profile' }).waitFor()
      await look('profile-check', 'Check profile')
      await tap('Save profile')
      await page.getByRole('heading', { name: 'Today', exact: true }).waitFor()
      await look('home', 'Home')
      await tap(nav(page, 'Jobs'))
      await page.getByRole('article').first().waitFor({ timeout: 60000 })
      await look('jobs', 'Job matches')
      await tap(page.getByRole('button', { name: 'Details' }))
      await look('job-details', 'Job details open')
      await tap(page.getByRole('button', { name: 'Save job' }))
      await tap(page.getByRole('link', { name: 'My applications' }))
      await page.getByRole('heading', { name: /Saved/ }).waitFor()
      await look('board', 'My applications')
    },
  },
  {
    id: 'ravi', name: 'Ravi', color: '#b45309', phone: 'Galaxy S9+ size, small', device: 'Galaxy S8', details: 'Text at 200%, dark mode',
    context: { viewport: { width: 360, height: 640 }, colorScheme: 'dark' }, textSize: 200,
    goal: 'Weak eyesight, uses very large text. Wants to practise an interview.',
    async play(kit) {
      const { page, look, tap } = kit
      await withProfile(kit, 'ravi', 'Ravi Kumar')
      await look('home', 'Home')
      await tap(nav(page, 'Learn'))
      await look('learn', 'Learn')
      await tap(page.getByRole('link', { name: /Mock interview/ }))
      await look('interviews', 'Mock interview start')
      await tap('Start interview')
      await page.getByLabel('Your answer').waitFor()
      await look('interview', 'Interview question')
      await page.getByLabel('Your answer').fill("I'm Ravi, a B.Tech graduate. I built a library project in Java and I am looking for a developer role.")
      await tap('Check my answer')
      await page.getByText(/You mentioned/).waitFor()
      await look('interview-feedback', 'Answer feedback')
      await tap('Finish now')
      await page.getByRole('heading', { name: 'Interview finished' }).waitFor()
      await look('interview-review', 'Interview review')
    },
  },
  {
    id: 'meena', name: 'Meena', color: '#2563eb', phone: 'iPhone 14', device: 'iPhone 14', engine: 'webkit', details: 'Normal text, light mode',
    goal: 'Wants a referral at a company she likes.',
    async play(kit) {
      const { page, look, tap } = kit
      await withProfile(kit, 'meena', 'Meena Iyer')
      await look('home', 'Home')
      await tap(page.getByRole('link', { name: 'See all companies' }))
      await page.getByLabel('Search companies').waitFor()
      await look('companies', 'Companies')
      await page.getByLabel('Search companies').fill('jump')
      await tap(page.getByRole('link', { name: /JumpCloud/ }))
      await page.getByRole('tab', { name: 'Openings' }).waitFor()
      await look('company', 'Company openings')
      await tap(page.getByRole('tab', { name: 'Hiring emails' }))
      await look('company-contacts', 'Hiring emails')
      await tap(page.getByRole('tab', { name: 'Referral' }))
      await look('company-referral', 'Referral help')
    },
  },
  {
    id: 'arjun', name: 'Arjun', color: '#be123c', phone: 'iPhone SE', device: 'iPhone SE', engine: 'webkit', details: 'Smallest screen, dark mode', context: { viewport: { width: 320, height: 568 }, colorScheme: 'dark' },
    goal: 'Got a suspicious job offer. Wants to know if it is a scam.',
    async play(kit) {
      const { page, look, tap, add } = kit
      await withProfile(kit, 'arjun', 'Arjun Reddy')
      await look('home', 'Home')
      await tap(nav(page, 'Inbox'))
      await look('inbox', 'Inbox')
      await page.getByLabel('From (optional)').fill('HR <hr.offers@gmail.com>')
      await page.getByLabel('Email text').fill('Congratulations! You are selected for Infosys. Pay Rs 2,500 refundable registration fee today and join our Telegram group to confirm your offer.')
      await tap('Check it')
      const verdict = page.getByText(/scam/i).last()
      await verdict.waitFor()
      await page.waitForTimeout(800)
      if (!(await page.locator('main').innerText()).match(/likely|high risk|scam/i)) add('goal', 'No clear verdict on the scam message')
      const seen = await page.getByText(/Likely job scam/).first().evaluate((e) => { const r = e.getBoundingClientRect(); return r.top >= 0 && r.bottom <= document.querySelector('nav.fixed').getBoundingClientRect().top })
      if (!seen) add('goal', 'The scam verdict is hidden behind the bottom bar')
      await look('scam-result', 'Scam check result')
    },
  },
  {
    id: 'sana', name: 'Sana', color: '#7c3aed', phone: 'iPad Mini', device: 'iPad Mini', engine: 'webkit', details: 'Tablet, light mode',
    goal: 'Wants to start a free learning plan and tick off the first step.',
    async play(kit) {
      const { page, look, tap } = kit
      await withProfile(kit, 'sana', 'Sana Khan')
      await look('home', 'Home')
      await tap(nav(page, 'Learn'))
      await page.getByRole('link', { name: /SQL & Databases/ }).first().waitFor()
      await look('learn', 'Learn')
      await tap(page.getByRole('link', { name: /SQL & Databases/ }))
      await page.getByRole('heading', { level: 1, name: 'SQL & Databases' }).waitFor()
      await look('roadmap', 'Roadmap')
      await tap('Start this roadmap')
      await tap(page.getByRole('checkbox'), 'First step done')
      await look('roadmap-started', 'Roadmap, first step done')
    },
  },
  {
    id: 'kiran', name: 'Kiran', color: '#0e7490', phone: 'Moto G4', device: 'Moto G4', details: 'Text at 130%, less motion', textSize: 130, reducedMotion: true,
    goal: 'Careful about privacy. Wants to add contact details, then delete everything.',
    async play(kit) {
      const { page, look, tap } = kit
      await withProfile(kit, 'kiran', 'Kiran Rao')
      await look('home', 'Home')
      await tap(nav(page, 'Profile'))
      await page.getByLabel('Phone').waitFor()
      await look('profile', 'Profile')
      await page.getByLabel('Phone').fill('+91 98765 43210')
      await tap('Save details')
      await page.getByText('Saved.').waitFor()
      await tap(page.getByRole('link', { name: 'Privacy notice' }))
      await page.getByRole('heading', { level: 1 }).waitFor()
      await look('privacy', 'Privacy notice')
      await page.goBack()
      await page.getByRole('button', { name: 'Delete my account' }).waitFor()
      await tap('Delete my account')
      await page.getByLabel('Type DELETE to confirm').fill('DELETE')
      await look('delete', 'Delete account')
      await tap('Delete forever')
      await page.getByRole('heading', { name: 'Real jobs. No scams, bro.' }).waitFor()
      await look('landing', 'Landing page')
    },
  },
  {
    id: 'vikram', name: 'Vikram', color: '#a16207', phone: 'iPhone SE', device: 'iPhone SE', engine: 'webkit', details: 'Text at 150%, signed out',
    textSize: 150, context: { viewport: { width: 320, height: 568 } },
    goal: 'Careful with money. Reads the pricing, refund and scam pages before signing up.',
    async play({ page, look, tap }) {
      await look('landing', 'Landing page')
      await tap(page.getByRole('navigation', { name: 'About NoScamBro' }).getByRole('link', { name: 'Pricing' }))
      await page.getByRole('heading', { level: 1, name: 'Pricing' }).waitFor()
      await look('pricing', 'Pricing')
      await tap(page.getByRole('link', { name: 'Refunds and cancellation' }).first())
      await look('refunds', 'Refunds')
      await tap(page.getByRole('link', { name: 'Job scam guide' }))
      await page.getByRole('heading', { level: 1, name: 'Job scam guide' }).waitFor()
      await tap(page.getByRole('button', { name: /See the warning signs/ }).first(), 'Turn the card')
      await page.waitForTimeout(900)
      await look('scams', 'Job scam guide')
      await tap(page.getByRole('link', { name: 'Contact' }))
      await look('contact', 'Contact')
      await tap(page.getByRole('link', { name: 'About' }))
      await look('about', 'About')
    },
  },
  {
    id: 'nisha', name: 'Nisha', color: '#0f766e', phone: 'Pixel 7', device: 'Pixel 7', details: 'Free plan, dark mode', context: { colorScheme: 'dark' },
    goal: 'Practises a lot. Uses up the free interviews, then tries to buy Pro.',
    expect: [402, 400],
    async play(kit) {
      const { page, look, tap, add, api } = kit
      await withProfile(kit, 'nisha', 'Nisha Verma')
      // Three practice interviews with an answer each: that's the free month.
      for (let i = 0; i < 3; i++) {
        const iv = await api('/api/interviews', { method: 'POST', body: '{}' })
        await api(`/api/interviews/${iv.id}/answers/0`, { method: 'PUT', body: JSON.stringify({ answer: 'I studied computer science and built a Java project.' }) })
      }
      await tap(nav(page, 'Learn'))
      await tap(page.getByRole('link', { name: /Mock interview/ }))
      await tap('Start interview')
      await page.getByText(/free mock interviews/).waitFor()
      await look('interview-limit', 'Free limit reached')
      await tap(page.getByRole('link', { name: /See NoScamBro Pro/ }))
      await page.getByRole('heading', { level: 1, name: 'Pricing' }).waitFor()
      await look('pricing', 'Pricing')
      await tap(page.getByRole('button', { name: /Get Pro for ₹79/ }))
      const error = page.getByRole('alert')
      await error.waitFor()
      if (!/Nothing was charged/.test(await error.innerText())) add('goal', `Unclear payment error: ${await error.innerText()}`)
      await look('pay-error', 'Payment not available')
      await tap(nav(page, 'Profile'))
      await page.getByRole('heading', { name: 'Your plan' }).waitFor()
      await look('profile', 'Profile with plan')
    },
  },
]
