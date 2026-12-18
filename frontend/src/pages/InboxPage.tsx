import { Mail, RefreshCw } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router-dom'
import { EmptyState } from '@/components/Card'
import { EmailRow, PasteCheck } from '@/components/inbox'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { useToken } from '@/lib/auth'
import { errorMessage } from '@/lib/errors'
import { type InboxFilter, useConnectGmail, useDisconnectGmail, useGmailStatus, useInbox, useSyncInbox } from '@/lib/inbox'
import { timeAgo } from '@/lib/jobs'

const FILTERS: InboxFilter[] = ['needs_reply', 'all', 'scams']

export function InboxPage() {
  const { t, i18n } = useTranslation()
  const token = useToken()
  const [params] = useSearchParams()
  const status = useGmailStatus()
  const connect = useConnectGmail()
  const disconnect = useDisconnectGmail()
  const sync = useSyncInbox()
  const [filter, setFilter] = useState<InboxFilter>('needs_reply')
  const connected = Boolean(status.data?.connected)
  const inbox = useInbox(filter, connected)
  const gmailResult = params.get('gmail')

  if (!token) {
    return (
      <div className="space-y-4">
        <h1 className="text-3xl font-extrabold tracking-tight">{t('inbox.title')}</h1>
        <div aria-hidden className="nsb-card nsb-tone nsb-tone-coral relative rotate-1 p-4 pt-5 select-none">
          <span className="absolute -top-3 right-3 -rotate-3 rounded-lg border-[3px] border-[#031a19] bg-pearl px-2.5 py-0.5 font-mono text-xs font-bold text-[#b3261e]">{t('inbox.sampleVerdict')}</span>
          <p className="font-mono text-xs font-medium uppercase">{t('inbox.sampleFrom')}</p>
          <p className="mt-1 text-sm font-medium">{t('inbox.sampleMsg')}</p>
        </div>
        <EmptyState text={t('inbox.signedOut')} />
        <Button asChild className="w-full"><Link to="/signin">{t('home.signInCta')}</Link></Button>
      </div>
    )
  }

  return (
    <div className="space-y-5">
      <header className="flex items-center justify-between gap-2">
        <h1 className="text-3xl font-extrabold tracking-tight">{t('inbox.title')}</h1>
        {connected && (
          <Button variant="ghost" size="sm" disabled={sync.isPending || status.data?.syncing} onClick={() => sync.mutate()}>
            <RefreshCw className={status.data?.syncing ? 'animate-spin' : ''} aria-hidden />
            {status.data?.syncing ? t('inbox.syncing') : t('inbox.sync')}
          </Button>
        )}
      </header>

      {gmailResult && (
        <Alert variant={gmailResult === 'connected' ? 'default' : 'destructive'}>
          <AlertDescription>{t(`inbox.gmail_${gmailResult}`, { defaultValue: t('inbox.gmail_error') })}</AlertDescription>
        </Alert>
      )}

      {status.data && !connected && (
        <section className="space-y-3 rounded-2xl bg-secondary p-4 text-secondary-foreground">
          <h2 className="flex items-center gap-2 font-semibold"><Mail className="size-5" aria-hidden />{t('inbox.connectTitle')}</h2>
          <ul className="list-disc space-y-1 pl-5 text-sm">
            <li>{t('inbox.promise1')}</li>
            <li>{t('inbox.promise2')}</li>
            <li>{t('inbox.promise3')}</li>
          </ul>
          {status.data.available ? (
            <>
              <p className="rounded-xl bg-background/60 p-3 text-sm" data-testid="gmail-unverified-note">{t('inbox.unverifiedNote')}</p>
              <Button className="w-full" disabled={connect.isPending} onClick={() => connect.mutate()}>{t('inbox.connect')}</Button>
            </>
          ) : (
            <p className="text-sm">{t('inbox.unavailable')}</p>
          )}
          {connect.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, connect.error)}</p>}
        </section>
      )}

      {connected && (
        <>
          <p className="text-sm text-muted-foreground">
            {status.data?.email} · {status.data?.lastSyncAt ? t('inbox.lastSync', { when: timeAgo(status.data.lastSyncAt, i18n.language) }) : t('inbox.neverSynced')}
          </p>
          <div role="tablist" aria-label={t('inbox.filters')} className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
            {FILTERS.map((f) => (
              <button
                key={f}
                role="tab"
                aria-selected={filter === f}
                onClick={() => setFilter(f)}
                className={`min-h-10 shrink-0 rounded-full border px-4 text-sm font-medium ${filter === f ? 'border-primary bg-primary text-primary-foreground' : 'border-input'}`}
              >
                {t(`inbox.filter_${f}`)}
              </button>
            ))}
          </div>
          {inbox.isLoading && <div className="h-24 animate-pulse rounded-2xl bg-muted" aria-hidden />}
          {inbox.data && inbox.data.length === 0 && <EmptyState text={t(`inbox.empty_${filter}`)} />}
          <ul className="space-y-3">
            {inbox.data?.map((e) => <EmailRow key={e.id} email={e} />)}
          </ul>
        </>
      )}

      <PasteCheck />

      {connected && (
        <Button variant="ghost" className="w-full text-destructive" disabled={disconnect.isPending} onClick={() => {
          if (window.confirm(t('inbox.disconnectConfirm'))) disconnect.mutate()
        }}>
          {t('inbox.disconnect')}
        </Button>
      )}
    </div>
  )
}
