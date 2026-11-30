import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { api, type Me } from '@/lib/api'
import { setToken, tokenFromFragment } from '@/lib/auth'

/** Landing page for the OAuth redirect: takes the token from the URL fragment, then removes it from history. */
export function AuthCallbackPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [token] = useState(() => tokenFromFragment(window.location.hash))
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    window.history.replaceState(null, '', window.location.pathname)
    if (!token) return
    setToken(token)
    api
      .get<Me>('/api/me')
      .then((me) => navigate(me.consentRequired ? '/consent' : me.profileStatus === 'CONFIRMED' ? '/' : '/onboarding', { replace: true }))
      .catch(() => setFailed(true))
  }, [token, navigate])

  if (!token || failed) {
    return (
      <div className="space-y-4 pt-16 text-center">
        <p role="alert">{t('signin.callbackFailed')}</p>
        <Button asChild>
          <Link to="/signin">{t('common.retry')}</Link>
        </Button>
      </div>
    )
  }
  return (
    <p role="status" className="pt-16 text-center text-muted-foreground">
      {t('common.loading')}
    </p>
  )
}
