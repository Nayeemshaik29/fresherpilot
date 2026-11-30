import { describe, expect, it } from 'vitest'
import { isIos, isIosSafari } from './platform'

const IPHONE_SAFARI = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1'
const IPHONE_CHROME = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/131.0 Mobile/15E148 Safari/604.1'
const ANDROID_CHROME = 'Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36'
const IPAD_DESKTOP_MODE = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15'

describe('platform detection', () => {
  it('detects iPhone Safari', () => expect(isIosSafari(IPHONE_SAFARI)).toBe(true))
  it('treats Chrome on iOS as iOS but not Safari', () => {
    expect(isIos(IPHONE_CHROME)).toBe(true)
    expect(isIosSafari(IPHONE_CHROME)).toBe(false)
  })
  it('does not flag Android', () => expect(isIos(ANDROID_CHROME)).toBe(false))
  it('does not flag Android UA even with Mac platform + touch (emulators)', () =>
    expect(isIos(ANDROID_CHROME, 5, 'MacIntel')).toBe(false))
  it('detects iPadOS desktop-mode via touch points', () => {
    expect(isIosSafari(IPAD_DESKTOP_MODE, 5, 'MacIntel')).toBe(true)
    expect(isIos(IPAD_DESKTOP_MODE, 0, 'MacIntel')).toBe(false)
  })
})
