import { useTranslation } from 'react-i18next'
import { EmptyState } from '../components/Card'

/** Shell for tabs built in later phases. */
export function PlaceholderPage({ section }: { section: 'jobs' | 'learn' | 'inbox' }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-bold">{t(`${section}.title`)}</h1>
      <EmptyState text={t(`${section}.empty`)} />
    </div>
  )
}
