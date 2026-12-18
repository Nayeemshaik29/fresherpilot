import { ArrowRight, Building2, GraduationCap, ShieldCheck, TriangleAlert, Users } from 'lucide-react'
import { m } from 'motion/react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { InstallBanner } from './InstallBanner'
import { Logo } from './Logo'
import { SiteFooter } from './PublicPage'

/** Signed-out home. The hero shows the product doing its job: a fake offer gets picked apart. */
export function Landing() {
  const { t } = useTranslation()
  const features = [
    { Icon: Building2, key: 'f1' },
    { Icon: Users, key: 'f2' },
    { Icon: GraduationCap, key: 'f3' },
  ] as const
  return (
    <div className="space-y-8">
      <section className="-mx-4 -mt-4 overflow-hidden rounded-b-[2rem] bg-teal-deep px-5 pt-8 pb-10 text-pearl">
        <Logo animated className="w-40 max-w-[60%]" />
        {/* Painted at once: this is what people see first on a slow connection. */}
        <h1 className="mt-8 text-[min(2.6rem,15vw)] leading-[1.05] font-extrabold">
          <span className="block">{t('landing.title1')} </span>
          <span className="block text-lime">{t('landing.title2')}</span>
        </h1>
        <p className="mt-4 text-pearl/85">{t('landing.lead')}</p>
        <Link to="/signin" className="mt-6 flex min-h-14 items-center justify-center gap-2 rounded-xl border-2 border-[#031a19] bg-lime text-lg font-bold text-teal-deep shadow-[3px_3px_0_#031a19]">
          {t('home.signInCta')}<ArrowRight className="size-5" aria-hidden />
        </Link>
        <ScamDemo />
      </section>

      <ul className="space-y-7">
        {features.map(({ Icon, key }) => (
          <m.li
            key={key}
            className={`nsb-card nsb-tone nsb-tone-${key === 'f1' ? 1 : key === 'f2' ? 3 : 0} flex gap-4 p-4`}
            initial={{ opacity: 0, y: 24 }}
            whileInView={{ opacity: 1, y: 0 }}
            viewport={{ once: true, amount: 0.5 }}
            transition={{ type: 'spring', stiffness: 180, damping: 22 }}
          >
            <span className="flex size-12 shrink-0 items-center justify-center rounded-xl border-2 border-[#031a19] bg-teal-deep text-lime" aria-hidden><Icon className="size-6" /></span>
            <div>
              <h2 className="text-lg font-bold">{t(`landing.${key}Title`)}</h2>
              <p className="mt-1 text-muted-foreground">{t(`landing.${key}Body`)}</p>
            </div>
          </m.li>
        ))}
      </ul>

      <div className="space-y-3">
        <p className="text-center text-sm text-muted-foreground">{t('landing.step')}</p>
        <Link to="/signin" className="flex min-h-14 items-center justify-center rounded-xl border-2 border-[#031a19] bg-lime font-bold text-teal-deep shadow-[3px_3px_0_#031a19]">{t('home.signInCta')}</Link>
      </div>
      <InstallBanner />
      <SiteFooter />
    </div>
  )
}

function ScamDemo() {
  const { t } = useTranslation()
  return (
    <figure className="mt-10">
      <m.div
        className="rounded-2xl rounded-bl-sm border-[3px] border-[#031a19] bg-pearl p-4 text-teal-deep shadow-[5px_5px_0_#031a19]"
        initial={{ y: 30, rotate: -3 }}
        animate={{ y: 0, rotate: -1 }}
        transition={{ type: 'spring', stiffness: 160, damping: 18, delay: 0.3 }}
      >
        <p className="flex items-center justify-between gap-2 text-sm"><strong>{t('landing.demoFrom')}</strong><span className="text-xs text-[#48605d]">{t('landing.demoVia')}</span></p>
        <p className="mt-2 leading-7">
          {t('landing.demo1')} <Flag at={1.4}>{t('landing.demoBad1')}</Flag> {t('landing.demo2')} <Flag at={1.8}>{t('landing.demoBad2')}</Flag> {t('landing.demo3')}{' '}
          <Flag at={2.2}>{t('landing.demoBad3')}</Flag>.
        </p>
      </m.div>
      <m.figcaption
        className="relative -mt-2 ml-6 flex items-start gap-3 rounded-2xl bg-lime p-4 text-teal-deep"
        initial={{ opacity: 0, scale: 1.5, rotate: 6 }}
        animate={{ opacity: 1, scale: 1, rotate: 1 }}
        transition={{ type: 'spring', stiffness: 380, damping: 20, delay: 2.7 }}
      >
        <ShieldCheck className="size-7 shrink-0" aria-hidden />
        <span><strong className="block font-heading text-lg leading-tight">{t('landing.demoVerdict')}</strong><span className="text-sm">{t('landing.demoWhy')}</span></span>
      </m.figcaption>
    </figure>
  )
}

/** A red flag: the highlight sweeps across the phrase. */
function Flag({ at, children }: { at: number; children: string }) {
  return (
    <span className="relative inline-block font-semibold">
      <m.span
        aria-hidden
        className="absolute -inset-x-0.5 inset-y-0.5 origin-left rounded bg-[#ffb4a8]"
        initial={{ scaleX: 0 }}
        animate={{ scaleX: 1 }}
        transition={{ duration: 0.3, ease: 'easeOut', delay: at }}
      />
      <span className="relative">{children}<TriangleAlert className="mb-0.5 ml-1 inline size-3.5" aria-hidden /></span>
    </span>
  )
}
