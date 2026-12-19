import { describe, expect, it } from 'vitest'
import { upiAppLinks } from './upiApps'

const link = 'upi://pay?pa=shop%40ybl&pn=NoScamBro&am=79.00&cu=INR&tn=NoScamBro%20Pro'

describe('upiAppLinks', () => {
  it('builds one link per app with the same payment details', () => {
    const apps = upiAppLinks(link, false)
    expect(apps.map((a) => a.name)).toEqual(['Google Pay', 'PhonePe', 'Paytm'])
    expect(apps[0].href).toBe('tez://upi/pay?pa=shop%40ybl&pn=NoScamBro&am=79.00&cu=INR&tn=NoScamBro%20Pro')
    expect(apps[1].href).toMatch(/^phonepe:\/\/pay\?pa=shop%40ybl&/)
    expect(apps[2].href).toMatch(/^paytmmp:\/\/pay\?pa=shop%40ybl&/)
  })

  it('uses the iPhone scheme for Google Pay on iOS', () => {
    expect(upiAppLinks(link, true)[0].href.startsWith('gpay://upi/pay?')).toBe(true)
  })

  it('returns nothing for a link that is not a UPI payment link', () => {
    expect(upiAppLinks('https://evil.example/pay?x=1', false)).toEqual([])
  })
})
