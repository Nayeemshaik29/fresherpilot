import { describe, expect, it } from 'vitest'
import { realSummary } from './inbox'

describe('realSummary', () => {
  it('hides a summary that only repeats the subject', () => {
    expect(realSummary({ subject: 'Sanika just messaged you', summary: 'Sanika just messaged you ' })).toBeNull()
    expect(realSummary({ subject: 'x', summary: '' })).toBeNull()
  })
  it('keeps a real summary', () => {
    expect(realSummary({ subject: 'Interview', summary: 'Technical round on Monday 10 AM; confirm by Friday.' }))
      .toBe('Technical round on Monday 10 AM; confirm by Friday.')
  })
})
