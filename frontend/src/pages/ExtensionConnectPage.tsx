import { useMutation } from '@tanstack/react-query'
import { Check, Puzzle } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { api } from '@/lib/api'
import { isProRequired } from '@/lib/billing'
import { errorMessage } from '@/lib/errors'
import { ProNeeded } from './PricingPage'

type Status = 'searching' | 'missing' | 'ready' | 'connected'

/** Same-origin messages only; the extension's content script on this page is the other end (extension/src/connect.ts). */
const send = (message: Record<string, string>) =>
  window.postMessage({ source: 'fresherpilot-web', ...message }, window.location.origin)

/** Hands the Chrome extension its own limited token, after the user says yes. */
export function ExtensionConnectPage() {
  const { t } = useTranslation()
  const [status, setStatus] = useState<Status>('searching')

  useEffect(() => {
    const onMessage = (e: MessageEvent) => {
      if (e.source !== window || e.origin !== window.location.origin || e.data?.source !== 'fresherpilot-extension') return
      if (e.data.type === 'ready') setStatus((s) => (s === 'connected' ? s : 'ready'))
      if (e.data.type === 'connected') setStatus('connected')
    }
    window.addEventListener('message', onMessage)
    send({ type: 'ping' })
    const timer = setTimeout(() => setStatus((s) => (s === 'searching' ? 'missing' : s)), 1500)
    return () => {
      window.removeEventListener('message', onMessage)
      clearTimeout(timer)
    }
  }, [])

  const connect = useMutation({
    mutationFn: () => api.post<{ token: string }>('/api/me/extension-token', {}),
    onSuccess: ({ token }) => send({ type: 'token', token }),
  })

  return (
    <div className="space-y-5 pt-6">
      <Puzzle aria-hidden className="size-10 text-primary" />
      <h1 className="text-3xl font-extrabold tracking-tight">{t('extension.title')}</h1>
      {status === 'connected' ? (
        <p role="status" className="flex items-center gap-2 font-medium"><Check aria-hidden />{t('extension.connected')}</p>
      ) : (
        <>
          <div className="space-y-2 text-sm">
            <p>{t('extension.can')}</p>
            <ul className="list-disc space-y-1 pl-5">
              <li>{t('extension.canRead')}</li>
              <li>{t('extension.canSave')}</li>
            </ul>
            <p>{t('extension.cannot')}</p>
          </div>
          {status === 'missing' && (
            <p role="alert" className="rounded-xl bg-secondary p-3 text-sm text-secondary-foreground">{t('extension.missing')}</p>
          )}
          <Button className="w-full" disabled={status !== 'ready' || connect.isPending} onClick={() => connect.mutate()}>
            {t('extension.connect')}
          </Button>
          {connect.isError && (isProRequired(connect.error) ? <ProNeeded message={errorMessage(t, connect.error)} /> : <p role="alert" className="text-sm text-destructive">{errorMessage(t, connect.error)}</p>)}
        </>
      )}
    </div>
  )
}
