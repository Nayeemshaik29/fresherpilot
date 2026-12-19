import { BUSINESS } from './business'

/**
 * Terms, refunds and the scam guide, in plain English. Like the privacy notice, keep them in step with what the app
 * really does. Written for a small Indian service; have a lawyer read them before you rely on them.
 */
const who = BUSINESS.name ?? 'the person who runs NoScamBro'

export const TERMS: { title: string; points: string[] }[] = [
  { title: 'Who we are', points: [`NoScamBro is run by ${who}${BUSINESS.address ? `, ${BUSINESS.address}` : ''}. "We" means them; "you" means anyone using the app.`] },
  { title: 'What NoScamBro does', points: [
    'We show job openings that companies publish on their own career pages, check job messages for signs of scams, help you learn, and help you practise interviews.',
    'We do not hire anyone, we are not a recruitment agency, and we never ask for money to get you a job. Applications go to the company itself.',
    'Scam checks and match scores are help, not a guarantee. A message can be a scam even if we found no warning signs. Always check with the company directly.',
  ] },
  { title: 'Your account', points: [
    'You must be 18 or older. Sign in only with your own Google account, and keep it secure.',
    "Don't use NoScamBro to send spam, to collect other people's data, or to harm anyone. We may close accounts that do.",
  ] },
  { title: 'NoScamBro Pro', points: [
    `Pro costs ₹${BUSINESS.price} for ${BUSINESS.days} days, paid once by UPI to our business account. It does not renew by itself: nothing is charged again unless you buy again.`,
    'Pro adds unlimited mock interviews and the Chrome extension. Everything else stays free.',
    'If you buy Pro while you still have Pro, the new days are added to the end.',
    'Prices include all taxes we must charge. Your bank or payment app may add its own charges.',
  ] },
  { title: 'Refunds', points: ['Payments are not refundable once Pro is switched on, except for a double charge or a payment that did not unlock Pro. See the refund policy.'] },
  { title: 'Liability', points: [
    'We work hard to keep the information correct, but job openings change and companies can make mistakes. We are not responsible for decisions companies make about you.',
    'To the extent the law allows, our total liability to you is limited to what you paid us in the last 3 months.',
  ] },
  { title: 'Changes and law', points: [
    'We may update these terms. If a change matters, we will tell you in the app before it applies.',
    'These terms follow the laws of India.',
  ] },
]

export const REFUNDS: { title: string; points: string[] }[] = [
  { title: 'Cancelling', points: [
    `Pro is a one-time ₹${BUSINESS.price} payment for ${BUSINESS.days} days. There is no subscription and no auto-debit, so there is nothing to cancel: it simply ends.`,
  ] },
  { title: 'Refunds', points: [
    `All payments are final: we do not refund Pro once it has been switched on, even if you did not use it. Please check what Pro includes (see Pricing) before you pay ₹${BUSINESS.price}.`,
    'Exception 1: charged twice for the same purchase. We refund the extra payment in full, whenever you tell us.',
    'Exception 2: you paid but Pro did not turn on. If we cannot switch it on, we refund the payment in full.',
    'Refunds go back by UPI to the account you paid from, usually within 2 working days after we approve them.',
  ] },
  { title: 'How to ask', points: [
    `Email ${BUSINESS.email ?? 'us (address on the Contact page)'} from the email you sign in with. Include the 12-digit UTR number from your UPI app (it is also shown in Profile, under Your plan).`,
  ] },
  { title: 'Delivery', points: ['NoScamBro Pro is a digital service. It is switched on in the app as soon as the payment is confirmed; nothing is shipped.'] },
]

export interface Scam { name: string; message: string; signs: string[]; doThis: string }

/** Common job scams aimed at freshers in India. The messages are made up for teaching, in the style these scams use. */
export const SCAMS: Scam[] = [
  { name: 'The registration fee', message: 'Congratulations! You are shortlisted for TCS. Pay ₹2,500 refundable registration fee to confirm your interview slot.', signs: ['Asks for money', '"Refundable" to sound safe', 'Rushes you'], doThis: "Don't pay. Real companies never charge to apply, interview or join." },
  { name: 'The WhatsApp HR', message: 'Hi, I am HR from Infosys. Your profile is selected. Join our Telegram group for the next round and share Aadhaar and PAN.', signs: ['Moves to WhatsApp or Telegram', 'Asks for ID documents early', 'Free email or personal number'], doThis: 'Ask for an email from the company domain, then check that domain on its official careers page.' },
  { name: 'The laptop deposit', message: 'Offer letter attached. To receive your company laptop, pay ₹6,000 security deposit by UPI before joining date.', signs: ['A fee after an "offer"', 'UPI to a person', 'No interview happened'], doThis: 'Companies give equipment free. A real offer never needs a deposit.' },
  { name: 'The "training then job"', message: 'Guaranteed placement in MNC after our 3-month course. Course fee ₹35,000, 100% job guarantee.', signs: ['"Guaranteed job"', 'You pay, then they "place" you', 'Pressure to enrol today'], doThis: 'Learning is fine, but no one can guarantee a job. Use free roadmaps and apply directly.' },
  { name: 'The task scam', message: 'Part-time work from home! Earn ₹3,000 a day liking YouTube videos. First task: deposit ₹1,000 to unlock higher pay.', signs: ['Too easy money', 'You pay to "unlock" earnings', 'Telegram tasks'], doThis: 'This is fraud. Leave the group and report it at cybercrime.gov.in or call 1930.' },
  { name: 'The fake domain', message: 'Interview call from careers@accenture-hiring.in. Please confirm your bank details for salary processing.', signs: ['A look-alike domain', 'Bank details before joining', 'No official job ID'], doThis: "Check the domain against the company's own site. NoScamBro lists the real careers pages." },
]
