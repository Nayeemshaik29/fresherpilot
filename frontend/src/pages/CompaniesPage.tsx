import { ChevronRight, ExternalLink, Mail, Search } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { JobsNav } from '@/components/JobsNav'
import { StaggerItem } from '@/components/StaggerItem'
import { Input } from '@/components/ui/input'
import { type CompanySummary, useCompanies } from '@/lib/companies'
import { errorMessage } from '@/lib/errors'
import { timeAgo } from '@/lib/jobs'

const FILTERS = {
  all: () => true,
  new: (c: CompanySummary) => c.newToday > 0,
  fresher: (c: CompanySummary) => c.fresher > 0,
  contacts: (c: CompanySummary) => c.hasContacts,
}
type Filter = keyof typeof FILTERS

/** Every company we follow, newest openings first. */
export function CompaniesPage() {
  const { t, i18n } = useTranslation()
  const companies = useCompanies()
  const [filter, setFilter] = useState<Filter>('all')
  const [q, setQ] = useState('')
  const d = companies.data
  const items = (d?.items ?? []).filter((c) => FILTERS[filter](c) && c.name.toLowerCase().includes(q.trim().toLowerCase()))
  const checked = timeAgo(d?.checkedAt ?? null, i18n.language)

  return (
    <div className="space-y-4">
      <h1 className="text-3xl font-extrabold tracking-tight">{t('companies.title')}</h1>
      <JobsNav />
      {d && (
        <section className="rounded-2xl bg-teal-deep p-4 text-pearl dark:border">
          <p className="font-heading text-lg font-bold">{!d.checkedAt ? t('companies.notCheckedYet') : d.newToday > 0 ? t('companies.newToday', { count: d.newToday }) : t('companies.noneNew')}</p>
          <p className="text-sm text-pearl/85">{t('companies.summary', { openings: d.openings.toLocaleString('en-IN') })}{checked && ` · ${t('companies.checked', { when: checked })}`}</p>
        </section>
      )}
      <div className="relative">
        <Search className="pointer-events-none absolute top-1/2 left-3 size-5 -translate-y-1/2 text-muted-foreground" aria-hidden />
        <Input type="search" aria-label={t('companies.search')} placeholder={t('companies.search')} value={q} onChange={(e) => setQ(e.target.value)} className="bg-card pl-10" />
      </div>
      <div role="group" aria-label={t('companies.filter')} className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
        {(Object.keys(FILTERS) as Filter[]).map((f) => (
          <button
            key={f}
            type="button"
            aria-pressed={filter === f}
            onClick={() => setFilter(f)}
            className={`min-h-10 shrink-0 rounded-full border px-4 text-sm font-medium ${filter === f ? 'border-primary bg-primary text-primary-foreground' : 'border-input'}`}
          >
            {t(`companies.filter_${f}`)}
          </button>
        ))}
      </div>

      {companies.isLoading && <div className="h-40 animate-pulse rounded-2xl bg-muted" role="status" aria-label={t('common.loading')} />}
      {companies.isError && <p role="alert" className="text-destructive">{errorMessage(t, companies.error)}</p>}
      {d && items.length === 0 && <EmptyState text={t('companies.empty')} />}
      <ul key={filter} className="space-y-2">
        {items.map((c, i) => (
          <StaggerItem as="li" key={c.id} index={i}><Row c={c} /></StaggerItem>
        ))}
      </ul>
    </div>
  )
}

function Row({ c }: { c: CompanySummary }) {
  const { t } = useTranslation()
  return (
    <Link to={`/jobs/companies/${c.id}`} className="flex min-h-16 items-center gap-3 nsb-card p-3 hover:bg-secondary">
      <Monogram name={c.name} />
      <span className="min-w-0 flex-1">
        <span className="flex items-center gap-2">
          <span className="line-clamp-2 font-semibold">{c.name}</span>
          {c.hasContacts && <Mail className="size-4 shrink-0 text-muted-foreground" role="img" aria-label={t('companies.filter_contacts')} />}
        </span>
        <span className="block text-sm text-muted-foreground">
          {c.live ? t('companies.openings', { count: c.openings }) : t('companies.linkOnly')}
          {c.fresher > 0 && ` · ${t('companies.fresherCount', { count: c.fresher })}`}
        </span>
      </span>
      {c.newToday > 0 && <span className="shrink-0 rounded-full bg-lime px-2.5 py-1 text-xs font-bold text-teal-deep">{t('companies.newBadge', { count: c.newToday })}</span>}
      {c.live ? <ChevronRight className="size-5 shrink-0 text-muted-foreground" aria-hidden /> : <ExternalLink className="size-4 shrink-0 text-muted-foreground" aria-hidden />}
    </Link>
  )
}

/** Initials instead of company logos: those are trademarks, and an extra download each. */
export function Monogram({ name }: { name: string }) {
  return <span aria-hidden className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-teal-deep font-heading dark:bg-secondary font-bold text-lime">{name.charAt(0).toUpperCase()}</span>
}
