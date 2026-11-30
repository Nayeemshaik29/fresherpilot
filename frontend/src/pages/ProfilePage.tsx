import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { EmptyState } from '../components/Card'
import { applyTheme, getTheme, type Theme } from '../lib/theme'

export function ProfilePage() {
  const { t } = useTranslation()
  const [theme, setTheme] = useState<Theme>(getTheme())
  const choose = (next: Theme) => {
    setTheme(next)
    applyTheme(next)
  }

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">{t('profile.title')}</h1>
      <EmptyState text={t('profile.empty')} />
      <fieldset>
        <legend className="mb-2 font-semibold">{t('profile.theme')}</legend>
        <div className="grid grid-cols-3 gap-2" role="radiogroup">
          {(['light', 'dark', 'system'] as const).map((opt) => (
            <button
              key={opt}
              role="radio"
              aria-checked={theme === opt}
              onClick={() => choose(opt)}
              className={`min-h-12 rounded-xl border font-medium ${
                theme === opt ? 'border-brand-600 bg-brand-50 text-brand-700 dark:bg-brand-700/20 dark:text-brand-100' : 'border-slate-300 dark:border-slate-700'
              }`}
            >
              {t(`profile.${opt}`)}
            </button>
          ))}
        </div>
      </fieldset>
    </div>
  )
}
