import type { ReactNode } from 'react'

export function Card({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="rounded-2xl border border-slate-200 p-4 dark:border-slate-800">
      <h2 className="mb-2 font-semibold">{title}</h2>
      {children}
    </section>
  )
}

export function EmptyState({ text }: { text: string }) {
  return <p className="text-sm text-slate-600 dark:text-slate-400">{text}</p>
}
