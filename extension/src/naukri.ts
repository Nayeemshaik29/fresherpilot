/**
 * Re-saves the user's own resume headline, unchanged, so Naukri shows the profile as recently updated. Runs once per
 * click, only on the user's profile page. Finds controls by their visible text because class names change; anything
 * unexpected stops and leaves the rest to the user.
 */
export const isNaukriProfile = (url: string | undefined) => {
  try {
    const u = new URL(url ?? '')
    return u.protocol === 'https:' && u.hostname === 'www.naukri.com' && u.pathname.startsWith('/mnjuser/profile')
  } catch {
    return false
  }
}

const said = (el: Element) => (el.textContent ?? '').replace(/\s+/g, ' ').trim().toLowerCase()

async function waitFor<T>(find: () => T | null | undefined, ms: number): Promise<T | null> {
  const end = Date.now() + ms
  for (;;) {
    const hit = find()
    if (hit) return hit
    if (Date.now() > end) return null
    await new Promise((r) => setTimeout(r, 100))
  }
}

export type RefreshResult = 'done' | 'manual'

export async function refreshHeadline(visible: (el: Element) => boolean, waitMs = 6000): Promise<RefreshResult> {
  const title = [...document.querySelectorAll('span, div, h1, h2, h3, h4, p')]
    .find((e) => e.childElementCount === 0 && said(e) === 'resume headline' && visible(e))
  let edit: HTMLElement | null = null
  for (let box = title?.parentElement, i = 0; box && i < 2 && !edit; box = box.parentElement, i++) {
    edit = box.querySelector<HTMLElement>('[class*="edit" i], [aria-label*="edit" i]')
  }
  if (!edit) return 'manual'

  const before = new Set([...document.querySelectorAll('textarea')].filter(visible))
  edit.click()
  const box = await waitFor(() => [...document.querySelectorAll('textarea')].find((t) => visible(t) && !before.has(t)), waitMs)
  // An empty box means the text hasn't loaded or this isn't the headline: saving could wipe it.
  if (!box || !(await waitFor(() => box.value.trim(), waitMs))) return 'manual'

  const form = box.closest('form, [role="dialog"]')
  const save = form && [...form.querySelectorAll<HTMLElement>('button, input[type="submit"]')]
    .filter((b) => visible(b) && (said(b) || (b as HTMLInputElement).value?.toLowerCase()) === 'save')
  if (save?.length !== 1) return 'manual'
  save[0].click()
  return (await waitFor(() => !box.isConnected || !visible(box), waitMs)) ? 'done' : 'manual'
}
