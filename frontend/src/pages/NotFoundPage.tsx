import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'

/** Unknown address: say so instead of silently showing Home. */
export function NotFoundPage() {
  const { t } = useTranslation()
  return (
    <div className="space-y-4 py-10 text-center">
      <h1 className="font-heading text-3xl font-extrabold tracking-tight">{t('notFound.title')}</h1>
      <p className="text-muted-foreground">{t('notFound.body')}</p>
      <Button asChild className="w-full"><Link to="/">{t('notFound.home')}</Link></Button>
    </div>
  )
}
