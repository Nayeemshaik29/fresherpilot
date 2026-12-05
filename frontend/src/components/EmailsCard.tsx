import { ArrowRight, ShieldAlert } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { realSummary, useGmailStatus, useInbox } from '@/lib/inbox'
import { Card, EmptyState } from './Card'

/** Home: emails waiting for a reply, plus a red count of likely scams. */
export function EmailsCard({ enabled }: { enabled: boolean }) {
  const { t } = useTranslation()
  const status = useGmailStatus()
  const connected = enabled && Boolean(status.data?.connected)
  const needsReply = useInbox('needs_reply', connected)
  const scams = useInbox('scams', connected)
  const items = needsReply.data ?? []
  const scamCount = scams.data?.length ?? 0

  return (
    <Card title={t('home.emails')}>
      {enabled && status.isPending ? (
        <div className="h-16 animate-pulse rounded-xl bg-muted" aria-busy="true" aria-label={t('common.loading', { defaultValue: 'Loading' })} />
      ) : !connected ? (
        <div className="space-y-3">
          <EmptyState text={t('home.emailsEmpty')} />
          {enabled && (
            <Button asChild variant="outline" className="w-full">
              <Link to="/inbox">{t('inbox.openInbox')}<ArrowRight aria-hidden /></Link>
            </Button>
          )}
        </div>
      ) : (
        <div className="space-y-3">
          {scamCount > 0 && (
            <Link to="/inbox" className="flex items-center gap-2 rounded-xl bg-red-600 p-3 text-sm font-semibold text-white">
              <ShieldAlert className="size-5" aria-hidden />
              {t('inbox.scamCount', { count: scamCount })}
            </Link>
          )}
          {items.length === 0 ? (
            <EmptyState text={t('inbox.empty_needs_reply')} />
          ) : (
            <ul className="-mx-2 divide-y">
              {items.slice(0, 3).map((e) => (
                <li key={e.id}>
                  <Link to={`/inbox/${e.id}`} className="block min-h-14 rounded-lg px-2 py-2 hover:bg-muted">
                    <span className="line-clamp-2 font-medium">{e.subject}</span>
                    <span className="line-clamp-2 text-sm text-muted-foreground">{realSummary(e) ?? e.company ?? e.fromName}</span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </Card>
  )
}
