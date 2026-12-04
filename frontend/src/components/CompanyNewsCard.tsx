import { ArrowRight, Building2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { useCompanies } from '@/lib/companies'

/** Home: what changed on company career pages since yesterday. */
export function CompanyNewsCard() {
  const { t } = useTranslation()
  const { data } = useCompanies()
  if (!data?.items?.length || !data.openings) return null
  const names = data.items.filter((c) => c.newToday > 0).slice(0, 3).map((c) => c.name)
  return (
    <section aria-labelledby="company-news" className="rounded-2xl bg-teal-deep p-5 text-pearl dark:border">
      <h2 id="company-news" className="flex items-center gap-2 font-semibold"><Building2 className="size-5 text-lime" aria-hidden />{t('companies.homeTitle')}</h2>
      <p className="mt-2 text-sm">
        {data.newToday > 0 ? t('companies.homeNew', { jobs: data.newToday }) : t('companies.summary', { openings: data.openings.toLocaleString('en-IN') })}
        {names.length > 0 && `: ${names.join(', ')}`}
      </p>
      <Link to="/jobs/companies" className="mt-3 flex min-h-12 items-center justify-center gap-2 rounded-lg bg-lime font-semibold text-teal-deep">
        {t('companies.homeCta')}<ArrowRight className="size-5" aria-hidden />
      </Link>
    </section>
  )
}
