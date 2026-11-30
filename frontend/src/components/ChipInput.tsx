import { X } from 'lucide-react'
import { type KeyboardEvent, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

interface Props {
  label: string
  hint?: string
  values: string[]
  onChange: (values: string[]) => void
  max?: number
  maxLength?: number
}

/** Tag list editor: Enter, comma or the Add button adds; duplicates (any case) are ignored. */
export function ChipInput({ label, hint, values, onChange, max = 60, maxLength = 60 }: Props) {
  const { t } = useTranslation()
  const id = useId()
  const [draft, setDraft] = useState('')

  const add = () => {
    const items = draft
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean)
    if (items.length === 0) return
    const next = [...values]
    for (const item of items) {
      if (next.length >= max) break
      if (!next.some((v) => v.toLowerCase() === item.toLowerCase())) next.push(item.slice(0, maxLength))
    }
    onChange(next)
    setDraft('')
  }

  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Enter' || e.key === ',') {
      e.preventDefault()
      add()
    } else if (e.key === 'Backspace' && draft === '' && values.length > 0) {
      onChange(values.slice(0, -1))
    }
  }

  return (
    <div className="space-y-2">
      <Label htmlFor={id}>{label}</Label>
      {values.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label={label}>
          {values.map((v) => (
            <li key={v} className="flex items-center gap-1 rounded-full bg-secondary py-1 pr-1 pl-3 text-sm text-secondary-foreground">
              {v}
              <button
                type="button"
                onClick={() => onChange(values.filter((x) => x !== v))}
                className="flex size-8 items-center justify-center rounded-full hover:bg-background/60 focus-visible:outline-2 focus-visible:outline-ring"
                aria-label={t('profileForm.removeItem', { item: v })}
              >
                <X className="size-4" aria-hidden />
              </button>
            </li>
          ))}
        </ul>
      )}
      <div className="flex gap-2">
        <Input
          id={id}
          value={draft}
          maxLength={maxLength * 3}
          onChange={(e) => setDraft(e.target.value)}
          onKeyDown={onKey}
          onBlur={add}
          placeholder={hint}
          enterKeyHint="done"
          autoCapitalize="words"
        />
        <Button type="button" variant="secondary" onClick={add} disabled={!draft.trim() || values.length >= max}>
          {t('common.add')}
        </Button>
      </div>
    </div>
  )
}
