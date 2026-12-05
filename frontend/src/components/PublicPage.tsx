import { ArrowLeft } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'

const LINKS = ['about', 'pricing', 'scams', 'contact', 'terms', 'refunds', 'privacy'] as const

/** Shell for the public information pages: back link, title, body, footer. */
export function PublicPage({ title, lead, children }: { title: string; lead?: ReactNode; children: ReactNode }) {
  const { t } = useTranslation()
  return (
    <article className="space-y-6">
      <Link to="/" className="inline-flex min-h-11 items-center gap-1 text-sm text-muted-foreground"><ArrowLeft className="size-4" aria-hidden />{t('privacy.backHome')}</Link>
      <header className="space-y-2">
        <h1 className="text-3xl leading-tight font-extrabold">{title}</h1>
        {lead && <div className="text-muted-foreground">{lead}</div>}
      </header>
      {children}
      <SiteFooter />
    </article>
  )
}

export function SiteFooter() {
  const { t } = useTranslation()
  return (
    <footer className="border-t pt-5 pb-2 text-sm">
      <nav aria-label={t('site.footer')}>
        <ul className="grid grid-cols-[repeat(auto-fit,minmax(9.5rem,1fr))] gap-x-4 [&>li]:min-w-0">
          {LINKS.map((l) => <li key={l}><Link to={`/${l}`} className="flex min-h-11 items-center py-1 break-words text-muted-foreground underline-offset-4 hover:underline [overflow-wrap:anywhere]">{t(`site.${l}`)}</Link></li>)}
        </ul>
      </nav>
      <p className="mt-3 text-xs text-muted-foreground">{t('site.made')}</p>
    </footer>
  )
}

export function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-2">
      <h2 className="text-lg font-bold">{title}</h2>
      <div className="space-y-2 text-[15px] leading-relaxed [&_li]:ml-5 [&_li]:list-disc [&_ul]:space-y-1.5">{children}</div>
    </section>
  )
}
