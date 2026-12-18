import { ArrowLeft } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { NOTICE_SECTIONS, NOTICE_SUMMARY, PRIVACY_CONTACT, PRIVACY_VERSION } from '@/lib/privacyNotice'

/** Public privacy notice (no sign-in needed). */
export function PrivacyPage() {
  const { t } = useTranslation()
  return (
    <article className="space-y-6">
      <Link to="/" className="inline-flex min-h-10 items-center gap-1 text-sm text-muted-foreground">
        <ArrowLeft className="size-4" aria-hidden />
        {t('privacy.backHome')}
      </Link>
      <header className="space-y-1">
        <h1 className="text-3xl font-extrabold tracking-tight">{t('privacy.title')}</h1>
        <p className="text-sm text-muted-foreground">{t('privacy.version', { version: PRIVACY_VERSION })}</p>
      </header>
      <section aria-labelledby="summary" className="space-y-2 rounded-2xl bg-secondary p-4 text-secondary-foreground">
        <h2 id="summary" className="font-semibold">{t('privacy.inShort')}</h2>
        <ul className="list-disc space-y-1 pl-5 text-sm">
          {NOTICE_SUMMARY.map((p) => <li key={p}>{p}</li>)}
        </ul>
      </section>
      {NOTICE_SECTIONS.map((s) => (
        <section key={s.title} className="space-y-2">
          <h2 className="text-lg font-semibold">{s.title}</h2>
          <ul className="list-disc space-y-1.5 pl-5 text-sm">
            {s.points.map((p) => <li key={p}>{p}</li>)}
          </ul>
        </section>
      ))}
      <section className="space-y-2">
        <h2 className="text-lg font-semibold">{t('privacy.contactTitle')}</h2>
        <p className="text-sm">
          {PRIVACY_CONTACT ? (
            <>{t('privacy.contactBody')} <a className="font-medium underline" href={`mailto:${PRIVACY_CONTACT}`}>{PRIVACY_CONTACT}</a></>
          ) : (
            t('privacy.contactPending')
          )}
        </p>
      </section>
    </article>
  )
}
