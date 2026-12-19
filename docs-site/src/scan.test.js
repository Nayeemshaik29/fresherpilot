import assert from 'node:assert/strict'
import { test } from 'node:test'
import { EXAMPLES } from './examples.js'
import { scan } from './scan.js'

const byLabel = (label) => EXAMPLES.find((e) => e.label === label)
const check = (label) => scan(byLabel(label).from, byLabel(label).body)

test('the scam examples are flagged and the real invite is clean', () => {
  assert.equal(check('Registration fee').risk, 'HIGH')
  assert.equal(check('WhatsApp HR').risk, 'HIGH')
  assert.notEqual(check('Laptop deposit').risk, 'NONE')
  assert.equal(check('Real interview invite').risk, 'NONE')
})

// Same input as classicFeeScamIsHighRisk in backend GmailUnitTest.
test('agrees with the server on its classic fee scam', () => {
  const r = scan('Infosys HR Team <infosys.hr.recruit@gmail.com>',
    'Dear candidate, you are selected without any interview. Pay a refundable security deposit of Rs. 4,999 via UPI '
    + 'to receive your offer letter. WhatsApp 98765 43210 within 24 hours.')
  assert.equal(r.risk, 'HIGH')
  for (const part of ['pay money', 'WhatsApp', 'free email address (gmail.com)', 'without an interview']) {
    assert.ok(r.reasons.some((reason) => reason.includes(part)), part)
  }
})

test('an empty message has no findings', () => {
  assert.deepEqual(scan('', ''), { risk: 'NONE', score: 0, reasons: [] })
})
