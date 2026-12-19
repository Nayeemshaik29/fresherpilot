/**
 * Deep links that open one specific UPI app with the amount and payee already filled in. They are built from the
 * order's own upi:// link, so nothing is stored or sent anywhere else. An app that is not installed simply does
 * nothing, which is why the plain "other UPI app" link stays next to them.
 */
export interface UpiAppLink {
  id: 'gpay' | 'phonepe' | 'paytm'
  name: string
  href: string
}

const PREFIX = 'upi://pay?'

export function upiAppLinks(upiLink: string, ios: boolean): UpiAppLink[] {
  if (!upiLink.startsWith(PREFIX)) return []
  const query = upiLink.slice(PREFIX.length)
  return [
    { id: 'gpay', name: 'Google Pay', href: `${ios ? 'gpay://upi/pay?' : 'tez://upi/pay?'}${query}` },
    { id: 'phonepe', name: 'PhonePe', href: `phonepe://pay?${query}` },
    { id: 'paytm', name: 'Paytm', href: `paytmmp://pay?${query}` },
  ]
}
