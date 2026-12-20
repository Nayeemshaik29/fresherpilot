/**
 * The privacy notice (India DPDP Act 2023), in simple English. Keep in sync with what the code actually does, and bump
 * PRIVACY_VERSION in the backend (UserGate) for material changes so every user re-accepts.
 */
export const PRIVACY_VERSION = '2026-12-18.1'

/** Set VITE_PRIVACY_CONTACT to the grievance officer's email before public launch. */
export const PRIVACY_CONTACT = (import.meta.env.VITE_PRIVACY_CONTACT as string | undefined) || null

export interface NoticeSection {
  title: string
  points: string[]
}

export const NOTICE_SUMMARY: string[] = [
  'We use your resume, profile and (if you connect it) your job emails only to find jobs, show skill gaps and help you reply. We never sell your data or show ads.',
  'Your resume and emails are read by rules on our own server. They are sent to an AI service only if that service has agreed not to use them to train its models.',
  'Gmail and email digests are optional. Nothing is ever sent from your Gmail without you tapping Send.',
  'You can download all your data or delete your account at any time from your Profile.',
  'NoScamBro is for people aged 18 or older.',
]

export const NOTICE_SECTIONS: NoticeSection[] = [
  {
    title: 'What we collect',
    points: [
      'From Google sign-in: your name, email address and profile photo.',
      'The text of the resume you upload (we do not keep the PDF file) and the profile you confirm: skills, education, projects, preferred cities and roles.',
      'Your job matches, saved jobs, application board and notes, and your learning progress.',
      'Only if you add them: contact details for job applications (phone, city, LinkedIn, GitHub and portfolio links).',
      'Only if you use the Chrome extension: the company, role and link of jobs you choose to save. It does not send us your browsing history or what is on other pages.',
      'Only if you practise mock interviews: the questions and the text of your answers. If you speak, your browser turns speech into text (most browsers send the sound to their maker, such as Google or Apple). We never receive or store your voice.',
      'Only if you buy Pro: that you told us you paid, the amount and the date (older payments may also have the UPI reference number you gave). We use them only to find your payment in our business UPI account and for tax records. We never see your UPI PIN or bank details.',
      'Only if you connect Gmail: job-related emails from the last 2 weeks (sender, subject and up to 4,000 characters of text) and an encrypted access token. Personal emails are skipped and never stored.',
      'Only if you turn them on: your notification settings and a technical push address for your device.',
      'The days you use the app and a rough estimate of how long (worked out from when you use its features, not from watching your screen). The owner of NoScamBro can see this together with your name, email, the city you entered, and the companies and roles you track, to count users and improve the app. We do not record your IP address or your device location.',
      'A log of actions in your account (for example "resume uploaded" or "email sent"), without email or resume content, for security.',
    ],
  },
  {
    title: 'Why we use it',
    points: [
      'To match you with jobs and explain why they fit.',
      'To show which skills employers want that you do not have yet, and suggest free courses.',
      'To sort recruiter emails, warn you about job scams and draft replies that you can edit and send.',
      'To fill job application forms with your details when you click the Chrome extension. Those details then go to the website you are applying on. You check and submit the form yourself.',
      'To send your daily digest, if you turn it on.',
      'We do not sell your data, use it for advertising, or let anyone else use it for their own purposes.',
    ],
  },
  {
    title: 'AI and other services we use',
    points: [
      'Job descriptions and your skill list may be sent to an AI service (Google Gemini, with Groq as a backup) to explain job matches.',
      'Your resume text, emails and interview answers are sent to an AI service only when it is a paid service that does not use the data to train or improve its models. Otherwise our own rules on our server do the work.',
      'Scam warnings never use AI. They come from fixed rules.',
      'Company pages show only job openings and team email addresses that companies published themselves. LinkedIn searches open in your own LinkedIn account: we do not read LinkedIn or store anyone\'s LinkedIn details.',
      'Gmail data is used only to provide the inbox features you see, in line with the Google API Services User Data Policy, including its Limited Use requirements. It is not used for ads or to train AI models.',
      'Our server runs on Render, and our database on Supabase in Mumbai, India. Emails are sent with Brevo or Resend if you turn on email digests. Pro is paid by UPI from your own UPI app straight to our business UPI account.',
    ],
  },
  {
    title: 'How long we keep it',
    points: [
      'Job emails: 60 days. Job listings: 30 days after they disappear from the source.',
      'Mock interviews: the latest 30, or until you delete them.',
      'Payment records: kept for 8 years because Indian tax law requires it, even if you delete your account (without your name or email).',
      'Your profile, applications and learning progress: until you delete your account.',
      'When you delete your account we delete everything above straight away and revoke our Gmail access with Google. The security log keeps only that an account was deleted, with nothing that identifies you.',
    ],
  },
  {
    title: 'Your rights (DPDP Act 2023)',
    points: [
      'Access: download a copy of all your data from Profile → Your data.',
      'Correction: edit your profile at any time.',
      'Erasure: delete your account from Profile → Your data. This is permanent.',
      'Withdraw consent: disconnect Gmail, turn off digests, or delete your account at any time.',
      'Grievance: contact us using the details below. If you are not satisfied, you can complain to the Data Protection Board of India.',
    ],
  },
  {
    title: 'Security',
    points: [
      'All connections use HTTPS. Gmail tokens are encrypted. We never ask for, or store, your Gmail, Naukri or LinkedIn password.',
      'Only you can see your data. We limit how often requests can be made to protect your account.',
    ],
  },
]
