import { describe, expect, it } from 'vitest'
import { fmtMinutes, usersCsv, type UserRow } from './admin'

const row = (over: Partial<UserRow>): UserRow => ({
  id: '1', name: 'Asha', email: 'asha@example.com', joinedAt: '2026-12-01T00:00:00Z', lastActiveAt: null, activeDays: 3, minutes: 65,
  visits: 4, city: 'Hyderabad', applications: 2, applied: 1, pro: false, ...over,
})

describe('admin helpers', () => {
  it('formats minutes', () => {
    expect(fmtMinutes(0)).toBe('–')
    expect(fmtMinutes(12)).toBe('12m')
    expect(fmtMinutes(65)).toBe('1h 05m')
  })

  it('exports CSV with quotes escaped and spreadsheet formulas defused', () => {
    const csv = usersCsv([row({ name: '=HYPERLINK("http://x")' }), row({ name: 'Say "hi"', city: null })])
    const lines = csv.split('\n')
    expect(lines[0]).toContain('"Email"')
    expect(lines[1].startsWith(`"'=HYPERLINK(""http://x"")"`)).toBe(true)
    expect(lines[2]).toContain('"Say ""hi"""')
  })
})
