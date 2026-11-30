import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, BellOff, Mail } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Label } from '@/components/ui/label'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { currentSubscription, disablePush, enablePush, pushSupport } from '@/lib/push'

interface Settings {
  pushAvailable: boolean
  vapidPublicKey: string | null
  emailAvailable: boolean
  digestPush: boolean
  digestEmail: boolean
  digestHour: number
  devices: number
}

const HOURS = Array.from({ length: 17 }, (_, i) => i + 6) // 06:00–22:00 IST

export function NotificationSettings({ email }: { email: string }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const settings = useQuery({ queryKey: ['notifications'], queryFn: () => api.get<Settings>('/api/notifications/settings') })
  const save = useMutation({
    mutationFn: (patch: Partial<Settings>) => api.put<Settings>('/api/notifications/settings', patch),
    onSuccess: (s) => qc.setQueryData(['notifications'], s),
  })
  const [subscribed, setSubscribed] = useState<boolean | null>(null)
  const support = pushSupport()
  useEffect(() => {
    void currentSubscription().then((s) => setSubscribed(Boolean(s)))
  }, [])
  const togglePush = useMutation({
    mutationFn: async (on: boolean) => {
      if (on) {
        const ok = await enablePush(settings.data!.vapidPublicKey!)
        if (!ok) throw new Error('denied')
      } else {
        await disablePush()
      }
      return on
    },
    onSuccess: (on) => {
      setSubscribed(on)
      void qc.invalidateQueries({ queryKey: ['notifications'] })
    },
  })
  const test = useMutation({ mutationFn: () => api.post<{ sent: number }>('/api/notifications/test', {}) })

  const s = settings.data
  if (!s) return null
  const hourLabel = (h: number) => new Date(2026, 0, 1, h).toLocaleTimeString([], { hour: 'numeric' })

  return (
    <section aria-labelledby="digest-title" className="space-y-4 rounded-2xl border p-4">
      <div>
        <h2 id="digest-title" className="font-semibold">{t('notify.title')}</h2>
        <p className="text-sm text-muted-foreground">{t('notify.body')}</p>
      </div>

      <div className="space-y-2">
        <p className="flex items-center gap-2 text-sm font-medium"><Bell className="size-4" aria-hidden />{t('notify.push')}</p>
        {!s.pushAvailable ? (
          <p className="text-sm text-muted-foreground">{t('notify.pushServerOff')}</p>
        ) : support === 'ios-install-first' ? (
          <p className="rounded-xl bg-secondary p-3 text-sm text-secondary-foreground">{t('notify.iosInstallFirst')}</p>
        ) : support === 'unsupported' ? (
          <p className="text-sm text-muted-foreground">{t('notify.pushUnsupported')}</p>
        ) : support === 'denied' ? (
          <p className="text-sm text-muted-foreground">{t('notify.pushDenied')}</p>
        ) : subscribed ? (
          <div className="flex flex-wrap gap-2">
            <Button size="sm" variant="secondary" disabled={test.isPending} onClick={() => test.mutate()}>{t('notify.test')}</Button>
            <Button size="sm" variant="ghost" disabled={togglePush.isPending} onClick={() => togglePush.mutate(false)}>
              <BellOff aria-hidden />{t('notify.pushOff')}
            </Button>
          </div>
        ) : (
          <Button size="sm" disabled={togglePush.isPending || subscribed === null} onClick={() => togglePush.mutate(true)}>
            <Bell aria-hidden />{t('notify.pushOn')}
          </Button>
        )}
        {togglePush.isError && <p role="alert" className="text-sm text-destructive">{t('notify.pushDeniedNow')}</p>}
        {test.data && <p role="status" className="text-sm">{t('notify.testSent', { count: test.data.sent })}</p>}
      </div>

      <div className="space-y-2">
        <p className="flex items-center gap-2 text-sm font-medium"><Mail className="size-4" aria-hidden />{t('notify.email')}</p>
        {s.emailAvailable ? (
          <div className="flex items-start gap-3">
            <Checkbox id="digest-email" className="mt-1 size-5" checked={s.digestEmail} disabled={save.isPending}
              onCheckedChange={(v) => save.mutate({ digestEmail: v === true })} />
            <Label htmlFor="digest-email" className="leading-snug font-normal">{t('notify.emailConsent', { email })}</Label>
          </div>
        ) : (
          <p className="text-sm text-muted-foreground">{t('notify.emailServerOff')}</p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor="digest-hour">{t('notify.hour')}</Label>
        <select id="digest-hour" value={s.digestHour} disabled={save.isPending} onChange={(e) => save.mutate({ digestHour: Number(e.target.value) })}
          className="h-12 w-full rounded-lg border border-input bg-background px-3 text-base">
          {HOURS.map((h) => <option key={h} value={h}>{hourLabel(h)} IST</option>)}
        </select>
      </div>
      {save.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, save.error)}</p>}
    </section>
  )
}
