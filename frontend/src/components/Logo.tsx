import { m } from 'motion/react'
import { LOGO_VIEWBOX, N_PATH, O_PATH, SHIELD_PATH, TICK_PATH, WORD_PATH } from '@/lib/logoPaths'

/** Letters take the text colour, so it works on pearl and on teal. `animated` assembles it once. */
export function Logo({ className, animated = false }: { className?: string; animated?: boolean }) {
  const from = (state: Record<string, number>) => (animated ? state : false)
  const spring = (delay: number) => ({ type: 'spring', stiffness: 260, damping: 20, delay }) as const
  return (
    <svg viewBox={LOGO_VIEWBOX} role="img" aria-label="NoScamBro" className={className}>
      <m.path d={N_PATH} fill="currentColor" fillRule="evenodd" initial={from({ opacity: 0, x: -40 })} animate={{ opacity: 1, x: 0 }} transition={spring(0)} />
      <m.g initial={from({ opacity: 0, scale: 0.5, rotate: -50 })} animate={{ opacity: 1, scale: 1, rotate: 0 }} transition={spring(0.12)}>
        <path d={SHIELD_PATH} fill="var(--color-lime)" />
        <path d={O_PATH} fill="currentColor" fillRule="evenodd" />
      </m.g>
      <m.path d={WORD_PATH} fill="currentColor" fillRule="evenodd" initial={from({ opacity: 0, y: 24 })} animate={{ opacity: 1, y: 0 }} transition={spring(0.3)} />
      <m.path d={TICK_PATH} fill="var(--color-lime)" initial={from({ opacity: 0, scale: 0 })} animate={{ opacity: 1, scale: 1 }} transition={spring(0.55)} />
    </svg>
  )
}
