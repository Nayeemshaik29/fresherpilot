import { describe, expect, it } from 'vitest'
import { checkScam } from './rules'

const check = (body: string, from = 'a@acme.com') => checkScam(from, 'Job', body)

describe('checkScam', () => {
  it('flags an invitation to a chat app without a phone number', () => {
    expect(check('Your profile is selected. Join our Telegram group for the next round and share Aadhaar and PAN.').risk).toBe('MEDIUM')
    for (const invite of ['Message me on WhatsApp', 'Please contact our HR manager on Telegram', 'Send your resume to our WhatsApp', 'Your interview will be conducted on Telegram', 'Apply here: https://t.me/infosys_jobs']) {
      expect(check(invite).score, invite).toBe(2)
    }
  })

  it('leaves a mere mention of the apps clean', () => {
    for (const mention of ['Our products include WhatsApp, Instagram and Telegram bots.', 'Join the WhatsApp team and help businesses message customers on WhatsApp.', 'Experience with the WhatsApp Business API is a plus. You will build chat on Telegram and WhatsApp.']) {
      expect(check(mention).risk, mention).toBe('NONE')
    }
  })

  it('matches the server on the no-interview phrase and gmx.com', () => {
    expect(check('You are selected for the post without any test.').score).toBe(2)
    expect(check('Our hiring team liked your profile.', 'x@gmx.com').score).toBe(2)
  })
})
