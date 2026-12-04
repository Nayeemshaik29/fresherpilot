import { ArrowLeft, Check, Copy, ExternalLink, GraduationCap, MapPin, Megaphone, ShieldAlert, UserSearch, Users } from 'lucide-react'
import { m } from 'motion/react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { StaggerItem } from '@/components/StaggerItem'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { type CompanyDetail, type Opening, useCompany } from '@/lib/companies'
import { errorMessage } from '@/lib/errors'
import { useCreateApplication } from '@/lib/tracker'
import { Monogram } from './CompaniesPage'

const TABS = ['openings', 'contacts', 'referral'] as const
type Tab = (typeof TABS)[number]

export function CompanyPage() {
  const { t } = useTranslation()
  const { id = '' } = useParams()
  const company = useCompany(id)
  const [tab, setTab] = useState<Tab>('openings')
  const d = company.data

  return (
    <div className="space-y-4">
      <Link to="/jobs/companies" className="inline-flex min-h-11 items-center gap-1 text-sm font-medium"><ArrowLeft className="size-4" aria-hidden />{t('companies.title')}</Link>
      {company.isLoading && <div className="h-40 animate-pulse rounded-2xl bg-muted" role="status" aria-label={t('common.loading')} />}
      {company.isError && <p role="alert" className="text-destructive">{errorMessage(t, company.error)}</p>}
      {d && (
        <>
          <header className="flex flex-wrap items-center gap-3">
            <Monogram name={d.company.name} />
            <div className="min-w-32 flex-1">
              <h1 className="line-clamp-2 text-2xl font-bold">{d.company.name}</h1>
              {d.company.live && <p className="text-sm text-muted-foreground">{t('companies.openings', { count: d.company.openings })}</p>}
            </div>
            <Button asChild variant="outline" size="sm">
              <a href={d.company.careersUrl} target="_blank" rel="noopener noreferrer">{t('companies.careers')}<ExternalLink aria-hidden /></a>
            </Button>
          </header>

          <div role="tablist" aria-label={t('companies.tabs')} className="relative grid grid-cols-3 rounded-xl bg-muted p-1">
            <m.span
              aria-hidden
              className="absolute inset-y-1 left-1 w-[calc((100%-0.5rem)/3)] rounded-lg bg-card shadow-sm dark:bg-secondary"
              initial={false}
              animate={{ x: `${TABS.indexOf(tab) * 100}%` }}
              transition={{ type: 'spring', stiffness: 420, damping: 36 }}
            />
            {TABS.map((x) => (
              <button
                key={x}
                id={`tab-${x}`}
                role="tab"
                type="button"
                aria-selected={tab === x}
                aria-controls="company-panel"
                onClick={() => setTab(x)}
                className={`relative min-h-11 text-sm font-semibold ${tab === x ? '' : 'text-muted-foreground'}`}
              >
                {t(`companies.tab_${x}`)}
              </button>
            ))}
          </div>

          <m.div key={tab} id="company-panel" role="tabpanel" aria-labelledby={`tab-${tab}`} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.2 }}>
            {tab === 'openings' && <Openings d={d} />}
            {tab === 'contacts' && <Contacts d={d} />}
            {tab === 'referral' && <Referral d={d} />}
          </m.div>
        </>
      )}
    </div>
  )
}

const FIRST = 20

function Openings({ d }: { d: CompanyDetail }) {
  const { t } = useTranslation()
  const [all, setAll] = useState(false)
  if (!d.company.live) return <EmptyState text={t('companies.noLive', { name: d.company.name })} />
  if (d.openings.length === 0) return <EmptyState text={t('companies.noOpenings')} />
  return (
    <div className="space-y-3">
      <ul className="space-y-2">
        {(all ? d.openings : d.openings.slice(0, FIRST)).map((o, i) => (
          <StaggerItem as="li" key={o.id} index={i}><OpeningRow o={o} /></StaggerItem>
        ))}
      </ul>
      {!all && d.openings.length > FIRST && (
        <Button variant="outline" className="w-full" onClick={() => setAll(true)}>{t('companies.showAll', { count: d.openings.length })}</Button>
      )}
    </div>
  )
}

function OpeningRow({ o }: { o: Opening }) {
  const { t } = useTranslation()
  const track = useCreateApplication()
  return (
    <article className="space-y-3 rounded-2xl border bg-card p-4">
      <div className="flex items-start justify-between gap-2">
        <h2 className="font-sans leading-snug font-semibold tracking-normal">{o.title}</h2>
        {o.isNew && <span className="shrink-0 rounded-full bg-lime px-2 py-0.5 text-xs font-bold text-teal-deep">{t('companies.isNew')}</span>}
      </div>
      <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted-foreground">
        <span className="inline-flex items-center gap-1"><MapPin className="size-3.5" aria-hidden />{o.remote ? t('jobs.remote') : o.location || t('jobs.india')}</span>
        {o.fresherFriendly && <Badge variant="secondary">{t('jobs.fresherFriendly')}</Badge>}
        {o.score !== null && <span>{t('jobs.match', { score: o.score })}</span>}
      </p>
      <div className="flex gap-2">
        <Button asChild className="flex-1"><a href={o.applyUrl} target="_blank" rel="noopener noreferrer">{t('jobs.apply')}<ExternalLink aria-hidden /></a></Button>
        <Button variant="outline" disabled={track.isPending || track.isSuccess} onClick={() => track.mutate({ jobId: o.id, stage: 'APPLIED' })}>
          {track.isSuccess ? <><Check aria-hidden />{t('companies.onBoard')}</> : t('companies.applied')}
        </Button>
      </div>
      {track.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, track.error)}</p>}
    </article>
  )
}

function Contacts({ d }: { d: CompanyDetail }) {
  const { t } = useTranslation()
  const name = d.company.name
  if (d.contacts.length === 0) return <EmptyState text={t('companies.noContacts', { name })} />
  return (
    <div className="space-y-3">
      <p className="text-sm text-muted-foreground">{t('companies.contactsIntro', { name })}</p>
      {d.contacts.map((c, i) => (
        <StaggerItem key={c.email} index={i}>
          <article className="space-y-2 rounded-2xl border bg-card p-4">
            <p className="text-sm font-semibold">{t(`companies.purpose_${c.purpose}`)}</p>
            <div className="flex items-center justify-between gap-2">
              <a href={`mailto:${c.email}`} className="min-w-0 py-2 font-medium break-all underline">{c.email}</a>
              <CopyButton text={c.email} />
            </div>
            <blockquote className="border-l-2 border-ring pl-3 text-sm text-muted-foreground">{c.note}</blockquote>
            <a href={c.sourceUrl} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-11 items-center gap-1 text-sm underline">{t('companies.source')}<ExternalLink className="size-3.5" aria-hidden /></a>
          </article>
        </StaggerItem>
      ))}
    </div>
  )
}

const WHO_ICON = { ALUMNI: GraduationCap, TEAM: Users, RECRUITERS: UserSearch, CAMPUS: Megaphone }

function Referral({ d }: { d: CompanyDetail }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-4">
      <p className="text-sm text-muted-foreground">{t('companies.referralIntro')}</p>
      <ul className="space-y-2">
        {d.referral.searches.map(({ who, url }, i) => {
          const Icon = WHO_ICON[who]
          return (
            <StaggerItem as="li" key={who} index={i}>
              <a href={url} target="_blank" rel="noopener noreferrer" className="flex min-h-16 items-center gap-3 rounded-2xl border bg-card p-3 hover:bg-secondary">
                <span aria-hidden className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-teal-deep text-lime dark:bg-secondary"><Icon className="size-5" /></span>
                <span className="min-w-0 flex-1"><span className="block font-semibold">{t(`companies.who_${who}`)}</span><span className="block text-sm text-muted-foreground">{t(`companies.who_${who}_why`)}</span></span>
                <ExternalLink className="size-4 shrink-0 text-muted-foreground" aria-hidden />
              </a>
            </StaggerItem>
          )
        })}
      </ul>
      <Template title={t('companies.noteTitle')} hint={t('companies.noteHint')} text={d.referral.note} />
      <Template title={t('companies.messageTitle')} hint={t('companies.messageHint')} text={d.referral.message} />
      <p className="flex items-start gap-2 text-sm font-medium"><ShieldAlert className="mt-0.5 size-4 shrink-0" aria-hidden />{t('companies.never')}</p>
    </div>
  )
}

function Template({ title, hint, text }: { title: string; hint: string; text: string }) {
  return (
    <section className="space-y-2 rounded-2xl border bg-card p-4">
      <div className="flex items-center justify-between gap-2"><h2 className="font-semibold">{title}</h2><CopyButton text={text} /></div>
      <p className="text-sm text-muted-foreground">{hint}</p>
      <p className="rounded-xl bg-muted p-3 text-sm whitespace-pre-line">{text}</p>
    </section>
  )
}

function CopyButton({ text }: { text: string }) {
  const { t } = useTranslation()
  const [done, setDone] = useState(false)
  return (
    <Button
      variant="outline"
      size="sm"
      onClick={() => void navigator.clipboard.writeText(text).then(() => {
        setDone(true)
        setTimeout(() => setDone(false), 2000)
      })}
    >
      {done ? <Check aria-hidden /> : <Copy aria-hidden />}
      <span aria-live="polite">{done ? t('companies.copied') : t('companies.copy')}</span>
    </Button>
  )
}
