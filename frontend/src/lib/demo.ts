/** True only in the offline demo app (mobile/). Normal builds drop everything behind it. */
export const DEMO = import.meta.env.VITE_DEMO === '1'

/** All API calls go through here: the real server, or the demo one inside the app. */
export async function send(url: string, path: string, init: RequestInit): Promise<Response> {
  if (DEMO) {
    const { demoFetch } = await import('@/demo/server')
    return demoFetch(init.method ?? 'GET', path, init.body ?? undefined)
  }
  return fetch(url, init)
}
