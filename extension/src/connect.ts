/** Runs only on our own /extension/connect page: passes the token the user approved to the background worker. */
const say = (type: string) => window.postMessage({ source: 'fresherpilot-extension', type }, window.location.origin)

window.addEventListener('message', async (e) => {
  if (e.source !== window || e.origin !== window.location.origin || e.data?.source !== 'fresherpilot-web') return
  if (e.data.type === 'ping') say('ready')
  if (e.data.type === 'token' && typeof e.data.token === 'string') {
    const ok = await chrome.runtime.sendMessage({ type: 'connect', token: e.data.token })
    if (ok) say('connected')
  }
})
say('ready')
