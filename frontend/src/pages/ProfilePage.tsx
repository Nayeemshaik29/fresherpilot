import { useQueryClient } from '@tanstack/react-query'
import { LogOut, Pencil, Upload } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { PlanCard } from '@/components/PlanCard'
import { ContactCard } from '@/components/ContactCard'
import { NotificationSettings } from '@/components/NotificationSettings'
import { YourData } from '@/components/YourData'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { setToken, useToken } from '@/lib/auth'
import { useMe, useProfile } from '@/lib/queries'
import { applyTheme, getTheme, type Theme } from '@/lib/theme'

export function ProfilePage() {
  const { t } = useTranslation()
  const token = useToken()
  const qc = useQueryClient()
  const me = useMe()
  const hasProfile = me.data ? me.data.profileStatus !== 'NONE' : false
  const profile = useProfile(Boolean(token) && hasProfile)
  const p = profile.data?.profile
  const [params] = useSearchParams()
  const unsubscribed = params.get('unsubscribed')

  const signOut = () => {
    setToken(null)
    qc.clear()
  }

  return (
    <div className="space-y-6">
      <h1 className="text-3xl font-extrabold tracking-tight">{t('profile.title')}</h1>

      {!token && (
        <div className="space-y-3">
          <EmptyState text={t('profile.empty')} />
          <Button asChild className="w-full">
            <Link to="/signin">{t('home.signInCta')}</Link>
          </Button>
        </div>
      )}

      {token && me.data && (
        <section className="space-y-4">
          <div className="flex items-center gap-3">
            {me.data.avatarUrl ? (
              <img src={me.data.avatarUrl} alt="" width={48} height={48} referrerPolicy="no-referrer" className="size-12 rounded-full" />
            ) : (
              <span className="flex size-12 items-center justify-center rounded-full bg-secondary text-lg font-semibold text-secondary-foreground" aria-hidden>
                {(p?.fullName ?? me.data.name ?? me.data.email).charAt(0).toUpperCase()}
              </span>
            )}
            <div className="min-w-0">
              <p className="line-clamp-2 font-semibold">{p?.fullName ?? me.data.name}</p>
              <p className="line-clamp-2 text-sm text-muted-foreground">{p?.headline ?? me.data.email}</p>
            </div>
          </div>

          {p ? (
            <>
              {p.skills.length > 0 && (
                <ul className="flex flex-wrap gap-2" aria-label={t('profileForm.skills')}>
                  {p.skills.map((s) => (
                    <li key={s}><Badge variant="secondary">{s}</Badge></li>
                  ))}
                </ul>
              )}
              {p.targetRoles.length > 0 && (
                <p className="text-sm"><span className="font-medium">{t('profileForm.targetRoles')}:</span> {p.targetRoles.join(', ')}</p>
              )}
              {p.preferredCities.length > 0 && (
                <p className="text-sm"><span className="font-medium">{t('profileForm.cities')}:</span> {p.preferredCities.join(', ')}</p>
              )}
            </>
          ) : (
            <EmptyState text={t('profile.noProfile')} />
          )}

          <div className="grid gap-2">
            {hasProfile && (
              <Button asChild variant="outline">
                <Link to="/onboarding"><Pencil aria-hidden />{t('profile.edit')}</Link>
              </Button>
            )}
            <Button asChild variant="outline">
              <Link to="/onboarding?step=upload"><Upload aria-hidden />{t('profile.uploadNew')}</Link>
            </Button>
          </div>
        </section>
      )}

      {unsubscribed && (
        <p role="status" className="rounded-xl bg-secondary p-3 text-sm text-secondary-foreground">
          {unsubscribed === '1' ? t('profile.unsubscribed') : t('profile.unsubscribeFailed')}
        </p>
      )}
      {token && me.data && <PlanCard />}
      {token && me.data && <ContactCard />}
      {token && me.data && <NotificationSettings email={me.data.email} />}

      <ThemePicker />

      {token && me.data && <YourData />}

      {token && (
        <Button variant="ghost" className="w-full text-destructive" onClick={signOut}>
          <LogOut aria-hidden />
          {t('profile.signOut')}
        </Button>
      )}
    </div>
  )
}

function ThemePicker() {
  const { t } = useTranslation()
  const [theme, setTheme] = useState<Theme>(getTheme())
  const choose = (next: Theme) => {
    setTheme(next)
    applyTheme(next)
  }
  return (
    <fieldset>
      <legend className="mb-2 font-semibold">{t('profile.theme')}</legend>
      <div className="grid grid-cols-3 gap-2" role="radiogroup">
        {(['light', 'dark', 'system'] as const).map((opt) => (
          <button
            key={opt}
            type="button"
            role="radio"
            aria-checked={theme === opt}
            onClick={() => choose(opt)}
            className={`min-h-12 rounded-xl border-2 font-bold ${theme === opt ? 'border-[#031a19] bg-lime text-[#06302f] shadow-[3px_3px_0_#031a19]' : 'border-input'}`}
          >
            {t(`profile.${opt}`)}
          </button>
        ))}
      </div>
    </fieldset>
  )
}
