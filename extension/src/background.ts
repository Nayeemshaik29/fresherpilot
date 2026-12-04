import { DAY_MS, NAUKRI_PROFILE, REMIND_AFTER_MS, WEB, type Stored } from './config'

// The token must never be readable from a web page's content script.
void chrome.storage.local.setAccessLevel({ accessLevel: 'TRUSTED_CONTEXTS' })

chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  const fromConnectPage = sender.id === chrome.runtime.id && sender.frameId === 0 && sender.origin === WEB
    && new URL(sender.url ?? WEB).pathname.startsWith('/extension/connect')
  if (msg?.type !== 'connect' || !fromConnectPage || typeof msg.token !== 'string' || msg.token.length > 4096) return
  void chrome.storage.local.set({ token: msg.token } satisfies Stored).then(() => reply(true))
  return true
})

const ALARM = 'naukri-reminder'

/** Alarms can be lost on browser restart or update, so make sure ours exists whenever the worker starts. */
void chrome.alarms.get(ALARM).then((a) => {
  if (!a) void chrome.alarms.create(ALARM, { delayInMinutes: 60, periodInMinutes: DAY_MS / 60_000 })
})

chrome.alarms.onAlarm.addListener(async (alarm) => {
  if (alarm.name !== ALARM) return
  const s = await chrome.storage.local.get<Stored>(['naukriReminder', 'naukriRefreshedAt'])
  if (!s.naukriReminder || Date.now() - (s.naukriRefreshedAt ?? 0) < REMIND_AFTER_MS) return
  await chrome.notifications.create(ALARM, {
    type: 'basic',
    iconUrl: 'icon128.png',
    title: 'Refresh your Naukri profile',
    message: 'Recently updated profiles are easier for recruiters to find. Click to open yours.',
  })
})

chrome.notifications.onClicked.addListener((id) => {
  if (id !== ALARM) return
  void chrome.tabs.create({ url: NAUKRI_PROFILE })
  void chrome.notifications.clear(id)
})
