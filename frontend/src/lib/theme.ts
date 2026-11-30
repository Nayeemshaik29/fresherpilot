export type Theme = 'light' | 'dark' | 'system'
const KEY = 'fp-theme'

export function getTheme(): Theme {
  try {
    return (localStorage.getItem(KEY) as Theme | null) ?? 'system'
  } catch {
    return 'system'
  }
}

export function applyTheme(theme: Theme) {
  const dark =
    theme === 'dark' || (theme === 'system' && window.matchMedia?.('(prefers-color-scheme: dark)').matches)
  document.documentElement.classList.toggle('dark', Boolean(dark))
  try {
    localStorage.setItem(KEY, theme)
  } catch {
    /* private mode: theme just won't persist */
  }
}
