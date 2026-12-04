import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'

interface Contact {
  phone: string | null
  currentCity: string | null
  linkedinUrl: string | null
  githubUrl: string | null
  portfolioUrl: string | null
}

const FIELDS = [
  { key: 'phone', type: 'tel', autoComplete: 'tel', maxLength: 20, placeholder: '+91 98765 43210' },
  { key: 'currentCity', type: 'text', autoComplete: 'address-level2', maxLength: 60, placeholder: 'Hyderabad' },
  { key: 'linkedinUrl', type: 'url', autoComplete: 'off', maxLength: 300, placeholder: 'https://www.linkedin.com/in/you' },
  { key: 'githubUrl', type: 'url', autoComplete: 'off', maxLength: 300, placeholder: 'https://github.com/you' },
  { key: 'portfolioUrl', type: 'url', autoComplete: 'off', maxLength: 300, placeholder: 'https://you.dev' },
] as const

/** Optional details the desktop extension types into application forms. */
export function ContactCard() {
  const { t } = useTranslation()
  const contact = useQuery({ queryKey: ['contact'], queryFn: () => api.get<Contact>('/api/profile/contact'), retry: false })
  return (
    <section aria-labelledby="contact-title" className="space-y-3 rounded-2xl border bg-card p-4">
      <div>
        <h2 id="contact-title" className="font-semibold">{t('contact.title')}</h2>
        <p className="text-sm text-muted-foreground">{t('contact.body')}</p>
      </div>
      {contact.data && <ContactForm initial={contact.data} />}
      {contact.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, contact.error)}</p>}
      {/* Full page load on purpose: the extension attaches to this page only when it loads. */}
      <a href="/extension/connect" className="hidden min-h-12 items-center text-sm underline md:flex">{t('contact.extensionLink')}</a>
    </section>
  )
}

function ContactForm({ initial }: { initial: Contact }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const [form, setForm] = useState<Record<keyof Contact, string>>({
    phone: initial.phone ?? '',
    currentCity: initial.currentCity ?? '',
    linkedinUrl: initial.linkedinUrl ?? '',
    githubUrl: initial.githubUrl ?? '',
    portfolioUrl: initial.portfolioUrl ?? '',
  })
  const save = useMutation({
    mutationFn: () => api.put<Contact>('/api/profile/contact', form),
    onSuccess: (saved) => qc.setQueryData(['contact'], saved),
  })
  return (
    <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); save.mutate() }}>
      {FIELDS.map(({ key, ...input }) => (
        <div key={key} className="space-y-1">
          <Label htmlFor={`contact-${key}`}>{t(`contact.${key}`)}</Label>
          <Input
            id={`contact-${key}`}
            {...input}
            pattern={input.type === 'url' ? 'https://.+' : undefined}
            title={input.type === 'url' ? t('contact.urlHint') : undefined}
            value={form[key]}
            onChange={(e) => { save.reset(); setForm({ ...form, [key]: e.target.value }) }}
          />
        </div>
      ))}
      <Button type="submit" variant="outline" className="w-full" disabled={save.isPending}>
        {save.isPending ? t('common.loading') : t('contact.save')}
      </Button>
      {save.isSuccess && <p role="status" className="text-sm">{t('contact.saved')}</p>}
      {save.isError && <p role="alert" className="text-sm text-destructive">{errorMessage(t, save.error)}</p>}
    </form>
  )
}
