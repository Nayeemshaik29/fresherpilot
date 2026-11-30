import { api } from './api'
import { isIos, isStandalone } from './platform'

/**
 * Web Push support state for this device. iOS only allows push in an installed (Home Screen) PWA, and every
 * platform needs a user tap before asking for permission.
 */
export type PushSupport = 'supported' | 'unsupported' | 'ios-install-first' | 'denied'

export function pushSupport(): PushSupport {
  if (typeof window === 'undefined') return 'unsupported'
  const ios = isIos(navigator.userAgent, navigator.maxTouchPoints, navigator.platform)
  if (ios && !isStandalone()) return 'ios-install-first'
  if (!('serviceWorker' in navigator) || !('PushManager' in window) || !('Notification' in window)) return 'unsupported'
  if (Notification.permission === 'denied') return 'denied'
  return 'supported'
}

function keyBytes(base64url: string): Uint8Array<ArrayBuffer> {
  const pad = '='.repeat((4 - (base64url.length % 4)) % 4)
  const raw = atob((base64url + pad).replace(/-/g, '+').replace(/_/g, '/'))
  const out = new Uint8Array(new ArrayBuffer(raw.length))
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i)
  return out
}

export async function currentSubscription(): Promise<PushSubscription | null> {
  if (pushSupport() !== 'supported') return null
  const reg = await navigator.serviceWorker.getRegistration()
  return (await reg?.pushManager.getSubscription()) ?? null
}

/** Must be called from a click handler (iOS and Chrome require a user gesture). */
export async function enablePush(vapidPublicKey: string): Promise<boolean> {
  const permission = await Notification.requestPermission()
  if (permission !== 'granted') return false
  const reg = await navigator.serviceWorker.ready
  const sub =
    (await reg.pushManager.getSubscription()) ??
    (await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(vapidPublicKey) }))
  await api.post<void>('/api/notifications/subscriptions', sub.toJSON())
  return true
}

export async function disablePush(): Promise<void> {
  const sub = await currentSubscription()
  if (!sub) return
  await api.del('/api/notifications/subscriptions', { endpoint: sub.endpoint })
  await sub.unsubscribe()
}
