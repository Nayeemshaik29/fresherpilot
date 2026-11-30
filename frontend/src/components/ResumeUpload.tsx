import { useMutation, useQueryClient } from '@tanstack/react-query'
import { FileText, Loader2, Upload } from 'lucide-react'
import { type FormEvent, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Label } from '@/components/ui/label'
import { api, type ProfileView } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { validateResume } from '@/lib/profile'

export function ResumeUpload({ consentGiven, onParsed }: { consentGiven: boolean; onParsed: (v: ProfileView) => void }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const inputRef = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [consent, setConsent] = useState(consentGiven)
  const [localError, setLocalError] = useState<string | null>(null)

  const upload = useMutation({
    mutationFn: (f: File) => {
      const form = new FormData()
      form.append('file', f)
      return api.upload<ProfileView>(`/api/profile/resume?consent=${consent}`, form)
    },
    onSuccess: (view) => {
      qc.setQueryData(['profile'], view)
      void qc.invalidateQueries({ queryKey: ['me'] })
      onParsed(view)
    },
  })

  const pick = (f: File | undefined) => {
    upload.reset()
    if (!f) return
    const problem = validateResume(f)
    setLocalError(problem ? t(`errors.${problem}`) : null)
    setFile(problem ? null : f)
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!file) return
    if (!consent) {
      setLocalError(t('errors.consent_required'))
      return
    }
    setLocalError(null)
    upload.mutate(file)
  }

  const error = localError ?? (upload.isError ? errorMessage(t, upload.error) : null)

  return (
    <form onSubmit={submit} className="space-y-5" aria-busy={upload.isPending}>
      <input
        ref={inputRef}
        type="file"
        accept="application/pdf,.pdf"
        className="sr-only"
        id="resume-file"
        aria-label={t('onboarding.chooseFile')}
        onChange={(e) => pick(e.target.files?.[0])}
      />
      <button
        type="button"
        onClick={() => inputRef.current?.click()}
        className="flex min-h-36 w-full flex-col items-center justify-center gap-2 rounded-2xl border-2 border-dashed border-input p-6 text-center hover:bg-muted focus-visible:outline-2 focus-visible:outline-ring"
      >
        {file ? (
          <>
            <FileText className="size-8 text-primary" aria-hidden />
            <span className="font-medium break-all">{file.name}</span>
            <span className="text-sm text-muted-foreground">{t('onboarding.changeFile')}</span>
          </>
        ) : (
          <>
            <Upload className="size-8 text-primary" aria-hidden />
            <span className="font-medium">{t('onboarding.chooseFile')}</span>
            <span className="text-sm text-muted-foreground">PDF · 2 MB</span>
          </>
        )}
      </button>

      {!consentGiven && (
        <div className="flex items-start gap-3">
          <Checkbox id="consent" checked={consent} onCheckedChange={(v) => setConsent(v === true)} className="mt-1 size-5" />
          <Label htmlFor="consent" className="leading-snug font-normal">
            {t('onboarding.consent')}
          </Label>
        </div>
      )}

      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}

      {upload.isPending && (
        <p role="status" className="flex items-center gap-2 text-sm text-muted-foreground">
          <Loader2 className="size-4 animate-spin" aria-hidden />
          {t('onboarding.uploading')}
        </p>
      )}

      <Button type="submit" size="lg" className="w-full" disabled={!file || upload.isPending}>
        {t('onboarding.upload')}
      </Button>
    </form>
  )
}
