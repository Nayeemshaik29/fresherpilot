import { useMutation } from '@tanstack/react-query'
import { ShieldCheck } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Logo } from '@/components/Logo'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, googleSignInUrl } from '@/lib/api'
import { setToken, useToken } from '@/lib/auth'
import { DEMO } from '@/lib/demo'
import { errorMessage } from '@/lib/errors'
import { useProviders } from '@/lib/queries'

export function SignInPage() {
  const { t } = useTranslation()
  const token = useToken()
  const [params] = useSearchParams()
  const providers = useProviders()
  const error = params.get('error')

  if (token) return <Navigate to="/" replace />

  return (
    <div className="mx-auto flex min-h-[70dvh] max-w-sm flex-col justify-center gap-6">
      <div className="space-y-2 text-center">
        <Logo className="mx-auto mb-6 w-52 max-w-full" />
        <h1 className="text-3xl font-extrabold tracking-tight">{t('signin.title')}</h1>
        <p className="text-muted-foreground">{t('signin.subtitle')}</p>
      </div>

      {error && (
        <Alert variant="destructive">
          <AlertDescription>{t(`signin.error_${error}`, { defaultValue: t('signin.callbackFailed') })}</AlertDescription>
        </Alert>
      )}

      {providers.data?.google !== false ? (
        <Button asChild size="lg" className="w-full" disabled={providers.isLoading}>
          <a href={googleSignInUrl}>
            <GoogleMark />
            {t('signin.google')}
          </a>
        </Button>
      ) : (
        !DEMO && <p className="text-center text-sm text-muted-foreground">{t('signin.googleMissing')}</p>
      )}

      <p className="flex items-start gap-2 text-sm text-muted-foreground">
        <ShieldCheck className="mt-0.5 size-4 shrink-0" aria-hidden />
        {t('signin.privacy')}
      </p>

      {providers.data?.devLogin && <DevLogin />}

      <Link to="/privacy" className="flex min-h-11 items-center justify-center text-sm text-muted-foreground underline">{t('signin.privacyLink')}</Link>
    </div>
  )
}

function DevLogin() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [email, setEmail] = useState(DEMO ? '' : 'dev@noscambro.local')
  const [name, setName] = useState(DEMO ? '' : 'Dev Fresher')
  const login = useMutation({
    mutationFn: () => api.post<{ token: string }>('/api/auth/dev-login', { email, name }),
    onSuccess: ({ token }) => {
      setToken(token)
      navigate('/', { replace: true })
    },
  })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    login.mutate()
  }
  return (
    <form onSubmit={submit} className="space-y-3 rounded-2xl border border-dashed p-4" aria-labelledby="dev-title">
      <div>
        <h2 id="dev-title" className="font-semibold">{t(DEMO ? 'demo.signInTitle' : 'signin.devTitle')}</h2>
        <p className="text-sm text-muted-foreground">{t(DEMO ? 'demo.signInHint' : 'signin.devHint')}</p>
      </div>
      <div className="space-y-1.5">
        <Label htmlFor="dev-email">{t('signin.email')}</Label>
        <Input id="dev-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
      </div>
      <div className="space-y-1.5">
        <Label htmlFor="dev-name">{t('signin.name')}</Label>
        <Input id="dev-name" required value={name} onChange={(e) => setName(e.target.value)} />
      </div>
      {login.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, login.error)}</p>}
      <Button type="submit" variant="outline" className="w-full" disabled={login.isPending}>
        {t(DEMO ? 'demo.signInCta' : 'signin.devCta')}
      </Button>
    </form>
  )
}

function GoogleMark() {
  return (
    <svg viewBox="0 0 24 24" className="size-5" aria-hidden>
      <path fill="#fff" d="M21.6 12.2c0-.7-.1-1.4-.2-2H12v3.8h5.4a4.6 4.6 0 0 1-2 3v2.5h3.2c1.9-1.7 3-4.3 3-7.3z" />
      <path fill="#fff" opacity=".85" d="M12 22c2.7 0 5-.9 6.6-2.4l-3.2-2.5c-.9.6-2 1-3.4 1-2.6 0-4.8-1.8-5.6-4.1H3.1v2.6A10 10 0 0 0 12 22z" />
      <path fill="#fff" opacity=".7" d="M6.4 14c-.2-.6-.3-1.3-.3-2s.1-1.4.3-2V7.4H3.1a10 10 0 0 0 0 9.2L6.4 14z" />
      <path fill="#fff" opacity=".55" d="M12 6c1.5 0 2.8.5 3.8 1.5l2.9-2.9A10 10 0 0 0 3.1 7.4L6.4 10C7.2 7.7 9.4 6 12 6z" />
    </svg>
  )
}
