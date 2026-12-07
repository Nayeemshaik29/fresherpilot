// The rules are the app's own browser copy of the server's ScamDetector. The page adds no rules of its own.
import { checkScam } from '../../frontend/src/demo/rules.ts'

export const scan = (from, body) => checkScam(from, '', body)

export const LEVELS = {
  NONE: { label: 'No warning signs found', advice: 'These rules found nothing. That does not prove the message is genuine.' },
  LOW: { label: 'Low risk', advice: 'One weak signal. Check the company’s careers page before you reply.' },
  MEDIUM: { label: 'Medium risk', advice: 'In the app you must acknowledge the warning before a reply can be sent.' },
  HIGH: { label: 'High risk', advice: 'In the app the server refuses to send a reply. Do not pay and do not share documents.' },
}
