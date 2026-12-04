import { m } from 'motion/react'
import type { ReactNode } from 'react'

/** List items rise in one after another. Later items share the last delay, so long lists never feel slow. */
export function StaggerItem({ index, children, as = 'div' }: { index: number; children: ReactNode; as?: 'div' | 'li' }) {
  const Tag = as === 'li' ? m.li : m.div
  return (
    <Tag initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.28, ease: 'easeOut', delay: Math.min(index, 7) * 0.045 }}>
      {children}
    </Tag>
  )
}
