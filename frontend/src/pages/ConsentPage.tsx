import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Label } from '@/components/ui/label'
import { api } from '@/lib/api'
import { setToken } from '@/lib/auth'
import { errorMessage } from '@/lib/errors'
import { NOTICE_SUMMARY } from '@/lib/privacyNotice'
import { useMe } from '@/lib/queries'

/** Shown after sign-in until the current privacy notice is accepted. Nothing is processed before this (DPDP). */
export function ConsentPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const me = useMe()
  const [adult, setAdult] = useState(false)
  const [agree, setAgree] = useState(false)
  const accept = useMutation({
    mutationFn: () => api.post<void>('/api/me/consent', { version: me.data!.privacyVersion, adult }),
    // The redirect below takes over as soon as the account says consent is given.
    onSuccess: () => qc.invalidateQueries({ queryKey: ['me'] }),
  })
  const decline = useMutation({
    mutationFn: () => api.del('/api/me', { confirm: 'DELETE' }),
    onSuccess: () => {
      setToken(null)
      qc.clear()
      navigate('/', { replace: true })
    },
  })

  if (me.data && !me.data.consentRequired) return <Navigate to={me.data.profileStatus === 'CONFIRMED' ? '/' : '/onboarding'} replace />

  return (
    <div className="space-y-5">
      <header className="space-y-1">
        <ShieldCheck className="size-8 text-primary" aria-hidden />
        <h1 className="text-3xl font-extrabold tracking-tight">{t('consent.title')}</h1>
        <p className="text-muted-foreground">{t('consent.body')}</p>
      </header>
      <ul className="list-disc space-y-2 rounded-2xl bg-secondary p-4 pl-8 text-sm text-secondary-foreground">
        {NOTICE_SUMMARY.map((p) => <li key={p}>{p}</li>)}
      </ul>
      <p className="text-sm">
        <Link to="/privacy" className="font-medium text-primary underline">{t('consent.readFull')}</Link>
      </p>
      <div className="space-y-3">
        <div className="flex items-start gap-3">
          <Checkbox id="adult" className="mt-1 size-5" checked={adult} onCheckedChange={(v) => setAdult(v === true)} />
          <Label htmlFor="adult" className="leading-snug font-normal">{t('consent.adult')}</Label>
        </div>
        <div className="flex items-start gap-3">
          <Checkbox id="agree" className="mt-1 size-5" checked={agree} onCheckedChange={(v) => setAgree(v === true)} />
          <Label htmlFor="agree" className="leading-snug font-normal">{t('consent.agree')}</Label>
        </div>
      </div>
      {(accept.isError || decline.isError) && <p role="alert" className="text-sm text-destructive">{errorMessage(t, accept.error ?? decline.error)}</p>}
      <Button size="lg" className="w-full" disabled={!adult || !agree || !me.data || accept.isPending} onClick={() => accept.mutate()}>
        {t('consent.accept')}
      </Button>
      <Button variant="ghost" className="w-full" disabled={decline.isPending} onClick={() => window.confirm(t('consent.declineConfirm')) && decline.mutate()}>
        {t('consent.decline')}
      </Button>
    </div>
  )
}
