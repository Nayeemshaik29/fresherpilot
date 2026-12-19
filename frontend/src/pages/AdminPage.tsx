import { Download, Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { Button } from '@/components/ui/button'
import { ApiError } from '@/lib/api'
import {
  fmtMinutes, useAdminUsers, useOverview, useUserDetail, usersCsv,
  type Count, type DayPoint, type Overview, type UserRow,
} from '@/lib/admin'
import { timeAgo } from '@/lib/jobs'

/** Owner only (ADMIN_EMAILS). Everyone else sees Not found, same as the server. */
export function AdminPage() {
  const { t } = useTranslation()
  const overview = useOverview()
  const [tab, setTab] = useState<'overview' | 'users'>('overview')
  if (overview.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-muted" />
  if (overview.error instanceof ApiError && overview.error.status === 404) {
    return (
      <div className="space-y-4 py-10 text-center">
        <h1 className="font-heading text-3xl font-extrabold tracking-tight">{t('notFound.title')}</h1>
        <Button asChild className="w-full"><Link to="/">{t('notFound.home')}</Link></Button>
      </div>
    )
  }
  if (!overview.data) return <p role="alert" className="text-sm text-destructive">{t('dash.loadError')}</p>
  return (
    <div className="space-y-4">
      <h1 className="text-3xl font-extrabold tracking-tight">{t('dash.title')}</h1>
      <p className="text-sm text-muted-foreground">{t('dash.private')}</p>
      <div className="flex gap-2" role="tablist">
        {(['overview', 'users'] as const).map((k) => (
          <Button key={k} role="tab" aria-selected={tab === k} variant={tab === k ? 'default' : 'outline'} className="flex-1" onClick={() => setTab(k)}>
            {t(k === 'overview' ? 'dash.tabOverview' : 'dash.tabUsers')}
          </Button>
        ))}
      </div>
      {tab === 'overview' ? <OverviewTab o={overview.data} /> : <UsersTab />}
      <Button asChild variant="outline" className="w-full"><Link to="/admin/payments">{t('dash.payments')}</Link></Button>
    </div>
  )
}

function Tile({ label, value, tone }: { label: string; value: string | number; tone: string }) {
  return (
    <div className={`nsb-card nsb-tone ${tone} p-3`}>
      <p className="text-3xl font-extrabold tracking-tight tabular-nums">{value}</p>
      <p className="text-xs font-medium text-muted-foreground">{label}</p>
    </div>
  )
}

function Block({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="nsb-card space-y-3 p-4">
      <h2 className="font-semibold">{title}</h2>
      {children}
    </section>
  )
}

/** Horizontal bars with the number at the end. Width is relative to the largest row. */
function Bars({ rows, empty }: { rows: Count[]; empty: string }) {
  const max = Math.max(1, ...rows.map((r) => r.count))
  if (rows.every((r) => r.count === 0)) return <EmptyState text={empty} />
  return (
    <ul className="space-y-2">
      {rows.map((r) => (
        <li key={r.label} className="space-y-1">
          <div className="flex justify-between gap-2 text-sm"><span className="min-w-0 break-words">{r.label}</span><span className="font-bold tabular-nums">{r.count}</span></div>
          <div className="h-2 rounded-full bg-muted"><div className="h-2 rounded-full bg-[#031a19] dark:bg-[#c8ff2e]" style={{ width: `${(r.count / max) * 100}%` }} /></div>
        </li>
      ))}
    </ul>
  )
}

/** 30 days, two bars a day: new sign-ups (lime) and active people (ink). Plain divs: no chart library. */
function DaysChart({ days }: { days: DayPoint[] }) {
  const { t } = useTranslation()
  const max = Math.max(1, ...days.map((d) => Math.max(d.signups, d.active)))
  return (
    <div>
      <div className="flex h-32 items-end gap-px" role="img" aria-label={`${t('dash.signups')}: ${days.reduce((a, d) => a + d.signups, 0)}, ${t('dash.active')}: ${Math.max(...days.map((d) => d.active))}`}>
        {days.map((d) => (
          <div key={d.day} className="flex h-full min-w-0 flex-1 items-end gap-px" title={`${d.day}: ${d.signups} / ${d.active}`}>
            <div className="w-1/2 rounded-t-sm bg-[#c8ff2e] ring-1 ring-[#031a19]/60" style={{ height: `${(d.signups / max) * 100}%` }} />
            <div className="w-1/2 rounded-t-sm bg-[#031a19] dark:bg-[#f6f3ec]" style={{ height: `${(d.active / max) * 100}%` }} />
          </div>
        ))}
      </div>
      <div className="mt-2 flex flex-wrap gap-4 text-xs text-muted-foreground">
        <span className="flex items-center gap-1"><i className="inline-block size-3 rounded-sm bg-[#c8ff2e] ring-1 ring-[#031a19]/60" />{t('dash.signups')}</span>
        <span className="flex items-center gap-1"><i className="inline-block size-3 rounded-sm bg-[#031a19] dark:bg-[#f6f3ec]" />{t('dash.active')}</span>
      </div>
    </div>
  )
}

function OverviewTab({ o }: { o: Overview }) {
  const { t, i18n } = useTranslation()
  const x = o.totals
  const funnel: Count[] = [
    { label: t('dash.fSignedUp'), count: x.users },
    { label: t('dash.fProfile'), count: x.profilesConfirmed },
    { label: t('dash.fSaved'), count: x.usersWithApplications },
    { label: t('dash.fApplied'), count: x.usersApplied },
    { label: t('dash.fInterview'), count: x.usersInterviewed },
  ]
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3">
        <Tile label={t('dash.users')} value={x.users} tone="nsb-tone-0" />
        <Tile label={t('dash.new7')} value={x.newLast7Days} tone="nsb-tone-1" />
        <Tile label={t('dash.activeToday')} value={x.activeToday} tone="nsb-tone-2" />
        <Tile label={t('dash.active7')} value={x.active7Days} tone="nsb-tone-3" />
        <Tile label={t('dash.active30')} value={x.active30Days} tone="nsb-tone-coral" />
        <Tile label={t('dash.returning')} value={x.returning30Days} tone="nsb-tone-0" />
        <Tile label={t('dash.pro')} value={x.proUsers} tone="nsb-tone-1" />
        <Tile label={t('dash.avgTime')} value={fmtMinutes(Math.round(o.avgMinutesPerActiveDay))} tone="nsb-tone-2" />
      </div>
      <p className="text-xs text-muted-foreground">{o.timeTrackingSince ? t('dash.timeNote', { since: o.timeTrackingSince }) : t('dash.timeNone')}</p>
      <Block title={t('dash.chart')}><DaysChart days={o.days} /></Block>
      <Block title={t('dash.spread')}><Bars rows={o.activeDaysSpread} empty="–" /></Block>
      <Block title={t('dash.funnel')}><Bars rows={funnel} empty="–" /></Block>
      <Block title={t('dash.cities')}>
        <Bars rows={o.cities} empty="–" />
        <p className="text-xs text-muted-foreground">{t('dash.noCity', { n: o.usersWithoutCity })}</p>
        <p className="text-xs text-muted-foreground">{t('dash.cityNote')}</p>
      </Block>
      <Block title={t('dash.stages')}><Bars rows={o.stages} empty="–" /></Block>
      <Block title={t('dash.companies')}><Bars rows={o.topCompanies} empty="–" /></Block>
      <Block title={t('dash.recent')}>
        {o.recentApplications.length === 0 ? <EmptyState text="–" /> : (
          <ul className="space-y-2">
            {o.recentApplications.map((r, i) => (
              <li key={i} className="text-sm">
                <p className="font-semibold">{r.name}</p>
                <p className="text-muted-foreground">{r.role} · {r.company} · {r.stage} · {timeAgo(r.at, i18n.language)}</p>
              </li>
            ))}
          </ul>
        )}
      </Block>
      <Block title={t('dash.actions')}><Bars rows={o.actions.map((a) => ({ ...a, label: a.label.replaceAll('_', ' ').toLowerCase() }))} empty="–" /></Block>
    </div>
  )
}

function UsersTab() {
  const { t } = useTranslation()
  const users = useAdminUsers(true)
  const [q, setQ] = useState('')
  const [open, setOpen] = useState<string | null>(null)
  const rows = useMemo(() => {
    const needle = q.trim().toLowerCase()
    const all = users.data ?? []
    return needle ? all.filter((u) => [u.name, u.email, u.city].some((f) => f?.toLowerCase().includes(needle))) : all
  }, [users.data, q])
  const download = () => {
    const url = URL.createObjectURL(new Blob([usersCsv(rows)], { type: 'text/csv' }))
    const a = document.createElement('a')
    a.href = url
    a.download = 'noscambro-users.csv'
    a.click()
    URL.revokeObjectURL(url)
  }
  if (users.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-muted" />
  if (users.isError) return <p role="alert" className="text-sm text-destructive">{t('dash.loadError')}</p>
  return (
    <div className="space-y-3">
      <div className="relative">
        <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden />
        <input
          value={q} onChange={(e) => setQ(e.target.value)} placeholder={t('dash.search')} aria-label={t('dash.search')}
          className="h-12 w-full rounded-xl border-2 border-[#031a19] bg-background pl-9 pr-3 text-base dark:border-[#f6f3ec]/55"
        />
      </div>
      <Button variant="outline" className="w-full" onClick={download} disabled={rows.length === 0}><Download aria-hidden />{t('dash.csv')} ({rows.length})</Button>
      {rows.length === 0 && <EmptyState text={t('dash.noUsers')} />}
      <ul className="space-y-3">
        {rows.map((u) => <UserCard key={u.id} u={u} open={open === u.id} toggle={() => setOpen(open === u.id ? null : u.id)} />)}
      </ul>
    </div>
  )
}

function UserCard({ u, open, toggle }: { u: UserRow; open: boolean; toggle: () => void }) {
  const { t, i18n } = useTranslation()
  return (
    <li className="nsb-card p-3">
      <button type="button" onClick={toggle} aria-expanded={open} className="w-full space-y-1 text-left">
        <p className="break-words text-base font-bold">{u.name ?? u.email}{u.pro && <span className="ml-2 rounded-full bg-[#c8ff2e] px-2 py-0.5 text-xs font-bold text-[#031a19]">Pro</span>}</p>
        <p className="break-all text-sm text-muted-foreground">{u.email}{u.city ? ` · ${u.city}` : ''}</p>
        <p className="text-xs text-muted-foreground">
          {u.lastActiveAt ? t('dash.last', { when: timeAgo(u.lastActiveAt, i18n.language) }) : t('dash.never')} · {t('dash.days', { count: u.activeDays })} · {t('dash.minutes', { time: fmtMinutes(u.minutes) })}
        </p>
        <p className="text-xs text-muted-foreground">{t('dash.apps', { applied: u.applied, n: u.applications })} · {t('dash.joined', { when: timeAgo(u.joinedAt, i18n.language) })}</p>
      </button>
      {open && <UserDetailPanel id={u.id} />}
    </li>
  )
}

function UserDetailPanel({ id }: { id: string }) {
  const { t, i18n } = useTranslation()
  const d = useUserDetail(id)
  if (d.isLoading) return <div className="mt-3 h-20 animate-pulse rounded-xl bg-muted" />
  if (!d.data) return <p role="alert" className="mt-3 text-sm text-destructive">{t('dash.loadError')}</p>
  const x = d.data
  return (
    <div className="mt-3 space-y-3 border-t-2 border-dashed border-[#031a19]/40 pt-3 text-sm">
      <p className="text-muted-foreground">{t('dash.detailMore', { interviews: x.interviews, steps: x.learningSteps, saved: x.jobsSaved })}</p>
      <div>
        <h3 className="font-semibold">{t('dash.detailApps')}</h3>
        {x.applications.length === 0 ? <EmptyState text="–" /> : (
          <ul className="space-y-1">{x.applications.map((a, i) => <li key={i}>{a.role} · {a.company} · <b>{a.stage}</b> · {timeAgo(a.updatedAt, i18n.language)}</li>)}</ul>
        )}
      </div>
      <div>
        <h3 className="font-semibold">{t('dash.detailUsage')}</h3>
        {x.usage.length === 0 ? <EmptyState text={t('dash.timeNone')} /> : (
          <ul className="space-y-1">{x.usage.map((s) => <li key={s.day}>{s.day} · {fmtMinutes(s.minutes)} · {t('dash.visits', { count: s.visits })}</li>)}</ul>
        )}
      </div>
      <div>
        <h3 className="font-semibold">{t('dash.detailActions')}</h3>
        <ul className="space-y-1">{x.recentActions.map((a, i) => <li key={i}>{a.action.replaceAll('_', ' ').toLowerCase()} · {timeAgo(a.at, i18n.language)}</li>)}</ul>
      </div>
    </div>
  )
}
