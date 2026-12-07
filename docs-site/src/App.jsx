import { AnimatePresence, motion } from 'framer-motion'
import { useState } from 'react'
import jobs from '../../docs/shot-jobs.jpg'
import guide from '../../docs/shot-scams.jpg'
import { EXAMPLES } from './examples.js'
import { LEVELS, scan } from './scan.js'

const REPO = 'https://github.com/Nayeemshaik29/fresherpilot'
const LIVE = 'https://noscambro.onrender.com'

const SERVER_ONLY = [
  ['Replies go somewhere else', 'The Reply-To address is on a different domain from the sender.'],
  ['The sender may be faked', 'The email failed the SPF, DKIM or DMARC check.'],
  ['The domain is brand new', 'The sender’s domain was registered less than 180 days ago.'],
]

function Inspector() {
  const [message, setMessage] = useState({ from: EXAMPLES[0].from, body: EXAMPLES[0].body })
  const result = scan(message.from, message.body)
  const empty = !message.body.trim()
  const level = empty ? { label: 'Nothing to check yet', advice: 'Paste a message or pick an example.' } : LEVELS[result.risk]
  const edit = (field) => (event) => setMessage((m) => ({ ...m, [field]: event.target.value }))

  return (
    <section className="inspector" aria-labelledby="check">
      <h2 id="check" className="sr-only">Check a message</h2>
      <div className="compose">
        <div className="examples" role="group" aria-label="Example messages">
          {EXAMPLES.map((e) => (
            <button key={e.label} type="button" aria-pressed={message.body === e.body} onClick={() => setMessage({ from: e.from, body: e.body })}>
              {e.label}
            </button>
          ))}
          <button type="button" onClick={() => setMessage({ from: '', body: '' })}>Clear</button>
        </div>
        <label htmlFor="from">Sender</label>
        <input id="from" value={message.from} onChange={edit('from')} placeholder="Name <address@company.com>" spellCheck="false" />
        <label htmlFor="body">Message</label>
        <textarea id="body" value={message.body} onChange={edit('body')} rows={8} placeholder="Paste the recruiter's message here" />
        <p className="small">What you type stays in this page. Nothing is sent or saved.</p>
      </div>

      <div className={`verdict ${result.risk.toLowerCase()}`}>
        <p className="level" role="status">{level.label}</p>
        <div className="meter" role="img" aria-label={`Score ${result.score}. Medium risk starts at 3 and high risk at 5.`}>
          {[0, 1, 2, 3, 4].map((i) => (
            <span key={i}>
              <motion.i initial={false} animate={{ scaleX: result.score > i ? 1 : 0 }} transition={{ duration: 0.25, delay: i * 0.05 }} />
            </span>
          ))}
        </div>
        <p className="small">Score {result.score}. Medium starts at 3, high at 5.</p>
        <ul>
          <AnimatePresence initial={false} mode="popLayout">
            {result.reasons.map((reason) => (
              <motion.li key={reason} layout initial={{ opacity: 0, x: 16 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0 }}>
                {reason}
              </motion.li>
            ))}
          </AnimatePresence>
        </ul>
        <p className="advice">{level.advice}</p>
        {(result.risk === 'HIGH' || result.risk === 'MEDIUM') && (
          <p className="small">Lost money or shared documents? Report it at <a href="https://cybercrime.gov.in">cybercrime.gov.in</a> or call 1930.</p>
        )}
      </div>
    </section>
  )
}

export default function App() {
  return (
    <>
      <main>
        <header>
          <h1>Is that job message a scam?</h1>
          <p>Paste it into NoScamBro’s checker. Fixed rules decide, not an AI, so a message cannot talk its way out of a warning.</p>
        </header>

        <Inspector />

        <section aria-labelledby="more">
          <h2 id="more">Three more checks need the real email</h2>
          <p>Pasted text has no email headers, so these run only in the app when Gmail is connected.</p>
          <ul className="serveronly">
            {SERVER_ONLY.map(([title, text]) => (
              <li key={title}><strong>{title}</strong><span>{text}</span></li>
            ))}
          </ul>
        </section>

        <section className="app" aria-labelledby="app">
          <div>
            <h2 id="app">The rest of NoScamBro</h2>
            <p>A free career agent for IT freshers in India: job matches, the skills you are missing, roadmaps, mock interviews and an application tracker.</p>
            <p className="links"><a className="primary" href={LIVE}>Open NoScamBro</a> <a href={REPO}>Read the code</a></p>
          </div>
          <img src={jobs} alt="Job feed with match score, skills you have and skills to learn (sample data)" loading="lazy" />
          <img src={guide} alt="Job scam guide with example scam messages" loading="lazy" />
        </section>
      </main>
      <footer>
        Built by Shaik Nayeem Basha, Associate Software Engineer.{' '}
        <a href="https://github.com/Nayeemshaik29">GitHub</a>{' '}
        <a href="https://www.linkedin.com/in/nayeem-shaik29/">LinkedIn</a>
      </footer>
    </>
  )
}
