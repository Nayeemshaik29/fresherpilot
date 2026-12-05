/**
 * Who runs NoScamBro. Payment partners (Cashfree) check these on the Contact, Terms and Refunds pages before allowing live payments.
 * Set at build time: VITE_BUSINESS_NAME (your legal name or business), VITE_CONTACT_EMAIL, VITE_BUSINESS_ADDRESS.
 */
const env = (k: string) => ((import.meta.env as Record<string, string | undefined>)[k] || '').trim() || null

export const BUSINESS = {
  name: env('VITE_BUSINESS_NAME'),
  email: env('VITE_CONTACT_EMAIL') ?? env('VITE_PRIVACY_CONTACT'),
  address: env('VITE_BUSINESS_ADDRESS'),
  /** Price shown on public pages; the server decides what is actually charged. */
  price: 79,
  days: 30,
  refundDays: 7,
}
