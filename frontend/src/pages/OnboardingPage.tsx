import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Sparkles } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { ProfileForm } from '@/components/ProfileForm'
import { ResumeUpload } from '@/components/ResumeUpload'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { api, type ProfileData, type ProfileView } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { emptyProfile } from '@/lib/profile'
import { useMe, useProfile } from '@/lib/queries'

type Step = 'upload' | 'review'

/** Step 1: upload resume → AI draft. Step 2: review/edit → save (CONFIRMED). `?step=upload` forces a new upload. */
export function OnboardingPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const [params] = useSearchParams()
  const me = useMe()
  const hasProfile = me.data ? me.data.profileStatus !== 'NONE' : false
  const profile = useProfile(hasProfile)
  const [manual, setManual] = useState(false)
  const [parsed, setParsed] = useState<ProfileView | null>(null)

  const save = useMutation({
    mutationFn: (data: ProfileData) => api.put<ProfileView>('/api/profile', data),
    onSuccess: (view) => {
      qc.setQueryData(['profile'], view)
      void qc.invalidateQueries({ queryKey: ['me'] })
      navigate('/', { replace: true })
    },
  })

  if (me.isLoading || (hasProfile && profile.isLoading)) {
    return <p role="status" className="pt-16 text-center text-muted-foreground">{t('common.loading')}</p>
  }

  const view = parsed ?? (params.get('step') === 'upload' ? null : (profile.data ?? null))
  const step: Step = view || manual ? 'review' : 'upload'

  if (step === 'upload') {
    return (
      <div className="space-y-6">
        <header className="space-y-1">
          <p className="text-sm font-medium text-primary">{t('onboarding.step1')}</p>
          <h1 className="text-3xl font-extrabold tracking-tight">{t('onboarding.uploadTitle')}</h1>
          <p className="text-muted-foreground">{t('onboarding.uploadBody')}</p>
        </header>
        <ResumeUpload consentGiven={me.data?.aiConsent ?? false} onParsed={setParsed} />
        <Button variant="link" className="w-full" onClick={() => setManual(true)}>
          {t('onboarding.skip')}
        </Button>
      </div>
    )
  }

  const note = !view ? t('onboarding.reviewManual') : view.parsedBy === 'basic' ? t('onboarding.reviewBasic') : view.parsedBy ? t('onboarding.reviewByAi') : null
  const initial = view?.profile ?? { ...emptyProfile(), fullName: me.data?.name ?? null }

  return (
    <div className="space-y-6">
      <header className="space-y-1">
        <p className="text-sm font-medium text-primary">{t('onboarding.step2')}</p>
        <h1 className="text-3xl font-extrabold tracking-tight">{t('onboarding.reviewTitle')}</h1>
      </header>
      {note && (
        <Alert>
          <Sparkles aria-hidden />
          <AlertDescription>{note}</AlertDescription>
        </Alert>
      )}
      <ProfileForm
        key={view?.updatedAt ?? 'manual'}
        initial={initial}
        saving={save.isPending}
        error={save.isError ? errorMessage(t, save.error) : null}
        onSave={(data) => save.mutate(data)}
      />
    </div>
  )
}
