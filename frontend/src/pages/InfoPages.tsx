import { BadgeCheck, Building2, GraduationCap, HeartHandshake, Mail, MapPin, ShieldCheck, TriangleAlert } from 'lucide-react'
import { m } from 'motion/react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { PublicPage, Section } from '@/components/PublicPage'
import { ShieldCoin, Tilt3D } from '@/components/Tilt3D'
import { BUSINESS } from '@/lib/business'
import { REFUNDS, SCAMS, TERMS, type Scam } from '@/lib/legal'

const Points = ({ list }: { list: { title: string; points: string[] }[] }) => <>{list.map((s) => <Section key={s.title} title={s.title}><ul>{s.points.map((p) => <li key={p}>{p}</li>)}</ul></Section>)}</>

export function AboutPage() {
  const { t } = useTranslation()
  const values = [
    { Icon: Building2, key: 'v1' }, { Icon: ShieldCheck, key: 'v2' }, { Icon: GraduationCap, key: 'v3' }, { Icon: HeartHandshake, key: 'v4' },
  ] as const
  return (
    <PublicPage title={t('about.title')} lead={t('about.lead')}>
      <div className="flex justify-center py-2">
        <ShieldCoin front={<ShieldCheck className="size-20 text-lime" strokeWidth={1.6} />} back={<span className="font-heading text-3xl font-extrabold">₹0</span>} />
      </div>
      <p className="text-center text-sm text-muted-foreground">{t('about.coin')}</p>
      <Section title={t('about.whyTitle')}><p>{t('about.why')}</p></Section>
      <ul className="grid gap-3 overflow-x-clip sm:grid-cols-2">
        {values.map(({ Icon, key }, i) => (
          <m.li key={key} initial={{ opacity: 0, rotateX: -35, y: 20 }} whileInView={{ opacity: 1, rotateX: 0, y: 0 }} viewport={{ once: true, amount: 0.4 }} transition={{ type: 'spring', stiffness: 160, damping: 20, delay: i * 0.06 }} style={{ transformPerspective: 700 }} className="rounded-2xl border bg-card p-4">
            <Icon className="size-6 text-ring" aria-hidden />
            <h2 className="mt-2 font-bold">{t(`about.${key}Title`)}</h2>
            <p className="mt-1 text-sm text-muted-foreground">{t(`about.${key}Body`)}</p>
          </m.li>
        ))}
      </ul>
      <Section title={t('about.freeTitle')}><p>{t('about.free', { price: BUSINESS.price })}</p></Section>
    </PublicPage>
  )
}

export function ContactPage() {
  const { t } = useTranslation()
  return (
    <PublicPage title={t('contact2.title')} lead={t('contact2.lead')}>
      <div className="space-y-3 rounded-2xl border bg-card p-5">
        {BUSINESS.name && <p className="font-semibold">{BUSINESS.name}</p>}
        {BUSINESS.email ? (
          <p className="flex items-center gap-2"><Mail className="size-5 shrink-0" aria-hidden /><a className="min-h-11 content-center font-medium break-all underline" href={`mailto:${BUSINESS.email}`}>{BUSINESS.email}</a></p>
        ) : <p className="text-muted-foreground">{t('contact2.pending')}</p>}
        {BUSINESS.address && <p className="flex items-start gap-2"><MapPin className="mt-0.5 size-5 shrink-0" aria-hidden />{BUSINESS.address}</p>}
        <p className="text-sm text-muted-foreground">{t('contact2.reply')}</p>
      </div>
      <Section title={t('contact2.payTitle')}><p>{t('contact2.pay')}</p></Section>
      <Section title={t('contact2.scamTitle')}><p>{t('contact2.scam')} <a className="underline" href="https://cybercrime.gov.in" target="_blank" rel="noopener noreferrer">cybercrime.gov.in</a>.</p></Section>
    </PublicPage>
  )
}

export function TermsPage() {
  const { t } = useTranslation()
  return <PublicPage title={t('site.terms')} lead={t('legal.updated', { date: '5 December 2026' })}><Points list={TERMS} /></PublicPage>
}

export function RefundsPage() {
  const { t } = useTranslation()
  return <PublicPage title={t('site.refunds')} lead={t('legal.updated', { date: '5 December 2026' })}><Points list={REFUNDS} /></PublicPage>
}

/** Each scam is a card that turns over in 3D: the message in front, the warning signs behind. */
export function ScamsPage() {
  const { t } = useTranslation()
  return (
    <PublicPage title={t('scams.title')} lead={t('scams.lead')}>
      <ul className="grid gap-4 overflow-x-clip p-1">{SCAMS.map((s, i) => <FlipCard key={s.name} scam={s} index={i} />)}</ul>
      <div className="rounded-2xl bg-teal-deep p-5 text-pearl dark:border">
        <h2 className="flex items-center gap-2 font-bold"><BadgeCheck className="size-5 text-lime" aria-hidden />{t('scams.checkTitle')}</h2>
        <p className="mt-1 text-sm text-pearl/85">{t('scams.checkBody')}</p>
        <Link to="/inbox" className="mt-3 flex min-h-12 items-center justify-center rounded-xl bg-lime font-bold text-teal-deep">{t('scams.checkCta')}</Link>
      </div>
    </PublicPage>
  )
}

function FlipCard({ scam, index }: { scam: Scam; index: number }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  // Both faces share one grid cell, so the card is as tall as its longer side.
  const face = 'col-start-1 row-start-1 flex flex-col rounded-2xl p-4 [backface-visibility:hidden]'
  return (
    <m.li initial={{ opacity: 0, y: 24 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true, amount: 0.3 }} transition={{ delay: Math.min(index, 3) * 0.05 }}>
      <Tilt3D max={6} className="rounded-2xl">
        <button type="button" aria-expanded={open} onClick={() => setOpen((o) => !o)} className="block w-full text-left [perspective:1000px]">
          <span className="sr-only">{open ? t('scams.showMessage') : t('scams.showSigns')}: </span>
          <m.span className="grid [transform-style:preserve-3d]" animate={{ rotateY: open ? 180 : 0 }} transition={{ type: 'spring', stiffness: 120, damping: 16 }}>
            <span className={`${face} border bg-card`} aria-hidden={open}>
              <span className="flex items-center justify-between text-xs font-semibold text-muted-foreground"><span>{scam.name}</span><TriangleAlert className="size-4" aria-hidden /></span>
              <span className="mt-3 rounded-xl bg-muted p-3 text-sm">{scam.message}</span>
              <span className="mt-auto pt-3 text-sm font-semibold underline">{t('scams.showSigns')}</span>
            </span>
            <span className={`${face} bg-teal-deep text-pearl [transform:rotateY(180deg)]`} aria-hidden={!open}>
              <span className="text-xs font-semibold text-lime">{scam.name}</span>
              <span className="mt-2 flex flex-wrap gap-1.5">{scam.signs.map((s) => <span key={s} className="rounded-full bg-[#ffb4a8] px-2 py-0.5 text-xs font-semibold text-teal-deep">{s}</span>)}</span>
              <span className="mt-3 flex-1 text-sm">{scam.doThis}</span>
              <span className="mt-auto pt-3 text-sm font-semibold underline">{t('scams.showMessage')}</span>
            </span>
          </m.span>
        </button>
      </Tilt3D>
    </m.li>
  )
}
