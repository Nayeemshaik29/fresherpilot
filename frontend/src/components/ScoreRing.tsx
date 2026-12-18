import { m } from 'motion/react'

/** Match score as a ring that fills once. The number carries the meaning; the colour only supports it. */
export function ScoreRing({ score, label, onLight = false }: { score: number; label: string; onLight?: boolean }) {
  return (
    <span role="img" aria-label={label} className="relative flex size-12 shrink-0 items-center justify-center">
      <svg viewBox="0 0 48 48" className="absolute inset-0 -rotate-90" aria-hidden>
        <circle cx="24" cy="24" r="21" fill="none" strokeWidth="5" className={onLight ? 'stroke-[#06302f]/15' : 'stroke-muted'} />
        <m.circle
          cx="24" cy="24" r="21" fill="none" strokeWidth="5" strokeLinecap="round"
          className={onLight ? 'stroke-[#06302f]' : score >= 45 ? 'stroke-[#3f8f3a] dark:stroke-lime' : 'stroke-muted-foreground'}
          initial={{ pathLength: 0 }}
          animate={{ pathLength: score / 100 }}
          transition={{ duration: 0.8, ease: 'easeOut' }}
        />
      </svg>
      <span className="text-xs font-bold" aria-hidden>{score}%</span>
    </span>
  )
}
