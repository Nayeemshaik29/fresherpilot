import { m, useMotionValue, useReducedMotion, useSpring, useTransform } from 'motion/react'
import type { ReactNode } from 'react'

/** Leans towards the finger or pointer in 3D, with a moving light. Still for people who ask for less motion. */
export function Tilt3D({ children, className, max = 10 }: { children: ReactNode; className?: string; max?: number }) {
  const still = useReducedMotion()
  const x = useMotionValue(0.5), y = useMotionValue(0.5)
  const sx = useSpring(x, { stiffness: 170, damping: 18 }), sy = useSpring(y, { stiffness: 170, damping: 18 })
  const rotateY = useTransform(sx, [0, 1], [-max, max]), rotateX = useTransform(sy, [0, 1], [max, -max])
  const glare = useTransform([sx, sy], ([gx, gy]: number[]) => `radial-gradient(circle at ${gx * 100}% ${gy * 100}%, rgb(255 255 255 / .22), transparent 55%)`)
  const move = (e: React.PointerEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect()
    x.set((e.clientX - r.left) / r.width)
    y.set((e.clientY - r.top) / r.height)
  }
  const rest = () => { x.set(0.5); y.set(0.5) }
  if (still) return <div className={className}>{children}</div>
  return (
    <div style={{ perspective: 900 }} onPointerMove={move} onPointerLeave={rest} onPointerUp={rest}>
      <m.div className={`relative ${className ?? ''}`} style={{ rotateX, rotateY, transformStyle: 'preserve-3d' }}>
        {children}
        <m.span aria-hidden className="pointer-events-none absolute inset-0 rounded-[inherit]" style={{ background: glare }} />
      </m.div>
    </div>
  )
}

/** A coin with the shield on one face: turns in 3D when it comes into view, flips again on tap. */
export function ShieldCoin({ front, back }: { front: ReactNode; back: ReactNode }) {
  const still = useReducedMotion()
  const turn = useMotionValue(0)
  const angle = useSpring(turn, { stiffness: 60, damping: 12 })
  return (
    <button type="button" aria-label="₹0. Flip the coin" onClick={() => turn.set(turn.get() + 180)} className="block size-44 [perspective:800px]">
      <m.span
        className="relative block size-full [transform-style:preserve-3d]"
        style={{ rotateY: still ? 0 : angle }}
        initial={false}
        whileInView={still ? undefined : { rotateX: [18, 0] }}
        onViewportEnter={() => !still && turn.get() === 0 && turn.set(360)}
        viewport={{ once: true, amount: 0.6 }}
      >
        <span className="absolute inset-0 flex items-center justify-center rounded-full bg-teal-deep text-pearl shadow-[inset_0_-10px_0_rgb(0_0_0/.25),0_18px_40px_-12px_rgb(6_48_47/.6)] ring-4 ring-lime/40 dark:shadow-[inset_0_-10px_0_rgb(0_0_0/.35),0_0_60px_-10px_rgb(200_255_46/.45)] [backface-visibility:hidden]">{front}</span>
        <span className="absolute inset-0 flex items-center justify-center rounded-full bg-lime text-teal-deep shadow-[inset_0_-10px_0_rgb(0_0_0/.15)] [backface-visibility:hidden] [transform:rotateY(180deg)]">{back}</span>
      </m.span>
    </button>
  )
}
