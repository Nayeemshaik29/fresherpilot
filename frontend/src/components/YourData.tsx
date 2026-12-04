import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Download, LogOut, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { API_BASE, api } from '@/lib/api'
import { getToken, setToken } from '@/lib/auth'
import { DEMO } from '@/lib/demo'
import { errorMessage } from '@/lib/errors'
import { disablePush } from '@/lib/push'

/** DPDP rights in one place: download everything, sign out on all devices, delete the account. */
export function YourData() {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [confirmText, setConfirmText] = useState('')
  const [deleting, setDeleting] = useState(false)

  const signOutLocally = () => {
    setToken(null)
    qc.clear()
    navigate('/', { replace: true })
  }

  const download = useMutation({
    mutationFn: async () => {
      const res = await fetch(`${API_BASE}/api/me/export`, { headers: { Authorization: `Bearer ${getToken()}` } })
      if (!res.ok) throw new Error(String(res.status))
      const blob = await res.blob()
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `noscambro-data-${new Date().toISOString().slice(0, 10)}.json`
      a.click()
      URL.revokeObjectURL(url)
    },
  })
  const everywhere = useMutation({ mutationFn: () => api.post<void>('/api/me/sign-out-everywhere', {}), onSuccess: signOutLocally })
  const remove = useMutation({
    mutationFn: async () => {
      await disablePush().catch(() => undefined)
      await api.del('/api/me', { confirm: 'DELETE' })
    },
    onSuccess: signOutLocally,
  })

  return (
    <section aria-labelledby="your-data" className="space-y-3 rounded-2xl border bg-card p-4">
      <div>
        <h2 id="your-data" className="font-semibold">{t('yourData.title')}</h2>
        <p className="text-sm text-muted-foreground">
          {t('yourData.body')} <Link to="/privacy" className="underline">{t('yourData.policy')}</Link>
        </p>
      </div>
      <div className="grid gap-2">
        {!DEMO && <Button variant="outline" disabled={download.isPending} onClick={() => download.mutate()}>
          <Download aria-hidden />{download.isPending ? t('common.loading') : t('yourData.download')}
        </Button>}
        <Button variant="outline" disabled={everywhere.isPending} onClick={() => everywhere.mutate()}>
          <LogOut aria-hidden />{t('yourData.signOutEverywhere')}
        </Button>
        {!deleting ? (
          <Button variant="ghost" className="text-destructive" onClick={() => setDeleting(true)}>
            <Trash2 aria-hidden />{t('yourData.delete')}
          </Button>
        ) : (
          <div className="space-y-2 rounded-xl border border-destructive/40 p-3">
            <p className="text-sm">{t('yourData.deleteWarning')}</p>
            <Label htmlFor="confirm-delete">{t('yourData.typeDelete')}</Label>
            <Input id="confirm-delete" autoComplete="off" autoCapitalize="characters" value={confirmText} onChange={(e) => setConfirmText(e.target.value)} />
            <div className="flex flex-wrap gap-2">
              <Button variant="outline" className="flex-1" onClick={() => { setDeleting(false); setConfirmText('') }}>{t('common.cancel')}</Button>
              <Button variant="destructive" className="flex-1" disabled={confirmText !== 'DELETE' || remove.isPending} onClick={() => remove.mutate()}>
                {t('yourData.deleteForever')}
              </Button>
            </div>
          </div>
        )}
      </div>
      {(download.isError || everywhere.isError || remove.isError) && (
        <p role="alert" className="text-sm text-destructive">{errorMessage(t, download.error ?? everywhere.error ?? remove.error)}</p>
      )}
    </section>
  )
}
