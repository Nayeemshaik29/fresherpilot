/** Platform detection used to pick the right install flow. Pure functions so they are testable. */

export function isIos(ua: string, maxTouchPoints = 0, platform = ''): boolean {
  if (/iPad|iPhone|iPod/.test(ua)) return true
  // iPadOS 13+ reports itself as Mac; touch support gives it away.
  return platform === 'MacIntel' && maxTouchPoints > 1 && /Macintosh/.test(ua) && !/Android/.test(ua)
}

/** Only real Safari can "Add to Home Screen" for a PWA with push on iOS < 17.4. */
export function isIosSafari(ua: string, maxTouchPoints = 0, platform = ''): boolean {
  return isIos(ua, maxTouchPoints, platform) && /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS|OPiOS|GSA/.test(ua)
}

export function isStandalone(): boolean {
  if (typeof window === 'undefined') return false
  const nav = window.navigator as Navigator & { standalone?: boolean }
  return nav.standalone === true || window.matchMedia?.('(display-mode: standalone)').matches === true
}

export function currentIosSafari(): boolean {
  if (typeof navigator === 'undefined') return false
  return isIosSafari(navigator.userAgent, navigator.maxTouchPoints, navigator.platform)
}

export function currentIos(): boolean {
  if (typeof navigator === 'undefined') return false
  return isIos(navigator.userAgent, navigator.maxTouchPoints, navigator.platform)
}
