import { Plus, Trash2 } from 'lucide-react'
import { type FormEvent, type ReactNode, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import type { ExperienceLevel, ProfileData } from '@/lib/api'
import { cleanProfile, emptyEducation, emptyExperience, emptyProject } from '@/lib/profile'
import { ChipInput } from './ChipInput'

const LEVELS: ExperienceLevel[] = ['FRESHER', 'INTERN', 'EXPERIENCED']

interface Props {
  initial: ProfileData
  saving: boolean
  error?: string | null
  onSave: (p: ProfileData) => void
}

export function ProfileForm({ initial, saving, error, onSave }: Props) {
  const { t } = useTranslation()
  const [p, setP] = useState<ProfileData>(initial)
  const set = <K extends keyof ProfileData>(k: K, v: ProfileData[K]) => setP((prev) => ({ ...prev, [k]: v }))
  const setItem = <K extends 'projects' | 'education' | 'experience'>(k: K, i: number, patch: Partial<ProfileData[K][number]>) =>
    setP((prev) => ({ ...prev, [k]: prev[k].map((row, j) => (j === i ? { ...row, ...patch } : row)) }))
  const removeItem = (k: 'projects' | 'education' | 'experience', i: number) =>
    setP((prev) => ({ ...prev, [k]: prev[k].filter((_, j) => j !== i) }))

  const submit = (e: FormEvent) => {
    e.preventDefault()
    onSave(cleanProfile(p))
  }

  return (
    <form onSubmit={submit} className="space-y-8">
      <Section title={t('profileForm.basics')}>
        <Field label={t('profileForm.fullName')}>
          {(id) => <Input id={id} value={p.fullName ?? ''} maxLength={200} autoComplete="name" onChange={(e) => set('fullName', e.target.value)} />}
        </Field>
        <Field label={t('profileForm.headline')} hint={t('profileForm.headlineHint')}>
          {(id, hintId) => <Input id={id} aria-describedby={hintId} value={p.headline ?? ''} maxLength={300} onChange={(e) => set('headline', e.target.value)} />}
        </Field>
        <fieldset className="space-y-2">
          <legend className="text-sm font-medium">{t('profileForm.level')}</legend>
          <div role="radiogroup" className="grid grid-cols-1 gap-2 sm:grid-cols-3">
            {LEVELS.map((lvl) => (
              <button
                key={lvl}
                type="button"
                role="radio"
                aria-checked={p.experienceLevel === lvl}
                onClick={() => set('experienceLevel', lvl)}
                className={`min-h-12 rounded-xl border px-3 text-left font-medium sm:text-center ${
                  p.experienceLevel === lvl ? 'border-primary bg-secondary text-secondary-foreground' : 'border-input'
                }`}
              >
                {t(`profileForm.${lvl}`)}
              </button>
            ))}
          </div>
        </fieldset>
      </Section>

      <Section title={t('profileForm.skills')}>
        <ChipInput label={t('profileForm.skills')} hint={t('profileForm.skillsHint')} values={p.skills} onChange={(v) => set('skills', v)} />
        <ChipInput label={t('profileForm.targetRoles')} hint={t('profileForm.targetRolesHint')} values={p.targetRoles} max={10} maxLength={100} onChange={(v) => set('targetRoles', v)} />
        <ChipInput label={t('profileForm.cities')} hint={t('profileForm.citiesHint')} values={p.preferredCities} max={10} onChange={(v) => set('preferredCities', v)} />
      </Section>

      <Section title={t('profileForm.projects')}>
        {p.projects.map((proj, i) => (
          <Row key={i} onRemove={() => removeItem('projects', i)} removeLabel={t('profileForm.removeSection', { section: t('profileForm.projects').toLowerCase() })}>
            <Field label={t('profileForm.projectName')}>
              {(id) => <Input id={id} required value={proj.name} maxLength={150} onChange={(e) => setItem('projects', i, { name: e.target.value })} />}
            </Field>
            <Field label={t('profileForm.projectDescription')}>
              {(id) => <Textarea id={id} rows={2} value={proj.description ?? ''} maxLength={600} onChange={(e) => setItem('projects', i, { description: e.target.value })} />}
            </Field>
            <ChipInput label={t('profileForm.projectTech')} values={proj.techStack} max={20} onChange={(v) => setItem('projects', i, { techStack: v })} />
            <Field label={t('profileForm.projectUrl')}>
              {(id) => (
                <Input id={id} type="url" inputMode="url" placeholder="https://github.com/…" value={proj.url ?? ''} maxLength={300} pattern="https?://.+" onChange={(e) => setItem('projects', i, { url: e.target.value })} />
              )}
            </Field>
          </Row>
        ))}
        {p.projects.length < 15 && <AddButton label={t('profileForm.addProject')} onClick={() => set('projects', [...p.projects, emptyProject()])} />}
      </Section>

      <Section title={t('profileForm.education')}>
        {p.education.map((ed, i) => (
          <Row key={i} onRemove={() => removeItem('education', i)} removeLabel={t('profileForm.removeSection', { section: t('profileForm.education').toLowerCase() })}>
            <Field label={t('profileForm.degree')}>
              {(id) => <Input id={id} value={ed.degree ?? ''} maxLength={150} onChange={(e) => setItem('education', i, { degree: e.target.value })} />}
            </Field>
            <Field label={t('profileForm.field')}>
              {(id) => <Input id={id} value={ed.field ?? ''} maxLength={150} onChange={(e) => setItem('education', i, { field: e.target.value })} />}
            </Field>
            <Field label={t('profileForm.institution')}>
              {(id) => <Input id={id} value={ed.institution ?? ''} maxLength={200} onChange={(e) => setItem('education', i, { institution: e.target.value })} />}
            </Field>
            <div className="grid grid-cols-3 gap-2">
              <Field label={t('profileForm.startYear')}>
                {(id) => <YearInput id={id} value={ed.startYear} onChange={(v) => setItem('education', i, { startYear: v })} />}
              </Field>
              <Field label={t('profileForm.endYear')}>
                {(id) => <YearInput id={id} value={ed.endYear} onChange={(v) => setItem('education', i, { endYear: v })} />}
              </Field>
              <Field label={t('profileForm.score')}>
                {(id) => <Input id={id} value={ed.score ?? ''} maxLength={40} onChange={(e) => setItem('education', i, { score: e.target.value })} />}
              </Field>
            </div>
          </Row>
        ))}
        {p.education.length < 8 && <AddButton label={t('profileForm.addEducation')} onClick={() => set('education', [...p.education, emptyEducation()])} />}
      </Section>

      <Section title={t('profileForm.experience')}>
        {p.experience.map((x, i) => (
          <Row key={i} onRemove={() => removeItem('experience', i)} removeLabel={t('profileForm.removeSection', { section: t('profileForm.experience').toLowerCase() })}>
            <Field label={t('profileForm.title')}>
              {(id) => <Input id={id} value={x.title ?? ''} maxLength={150} onChange={(e) => setItem('experience', i, { title: e.target.value })} />}
            </Field>
            <Field label={t('profileForm.company')}>
              {(id) => <Input id={id} value={x.company ?? ''} maxLength={150} onChange={(e) => setItem('experience', i, { company: e.target.value })} />}
            </Field>
            <Field label={t('profileForm.duration')}>
              {(id) => <Input id={id} value={x.duration ?? ''} maxLength={40} placeholder="3 months" onChange={(e) => setItem('experience', i, { duration: e.target.value })} />}
            </Field>
            <Field label={t('profileForm.summary')}>
              {(id) => <Textarea id={id} rows={2} value={x.summary ?? ''} maxLength={600} onChange={(e) => setItem('experience', i, { summary: e.target.value })} />}
            </Field>
          </Row>
        ))}
        {p.experience.length < 10 && <AddButton label={t('profileForm.addExperience')} onClick={() => set('experience', [...p.experience, emptyExperience()])} />}
      </Section>

      {error && <p role="alert" className="text-sm text-destructive">{error}</p>}

      <div className="sticky bottom-0 -mx-4 border-t bg-background/95 px-4 py-3 backdrop-blur" style={{ paddingBottom: 'calc(0.75rem + var(--safe-bottom))' }}>
        <Button type="submit" size="lg" className="w-full" disabled={saving}>
          {t('onboarding.saveCta')}
        </Button>
      </div>
    </form>
  )
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-4">
      <h2 className="text-lg font-semibold">{title}</h2>
      {children}
    </section>
  )
}

function Field({ label, hint, children }: { label: string; hint?: string; children: (id: string, hintId?: string) => ReactNode }) {
  const id = useId()
  const hintId = hint ? `${id}-hint` : undefined
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      {children(id, hintId)}
      {hint && <p id={hintId} className="text-sm text-muted-foreground">{hint}</p>}
    </div>
  )
}

function Row({ children, onRemove, removeLabel }: { children: ReactNode; onRemove: () => void; removeLabel: string }) {
  return (
    <div className="space-y-3 rounded-2xl border p-4">
      {children}
      <Button type="button" variant="ghost" className="text-destructive" onClick={onRemove}>
        <Trash2 aria-hidden />
        {removeLabel}
      </Button>
    </div>
  )
}

function AddButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <Button type="button" variant="outline" className="w-full" onClick={onClick}>
      <Plus aria-hidden />
      {label}
    </Button>
  )
}

function YearInput({ id, value, onChange }: { id: string; value: number | null; onChange: (v: number | null) => void }) {
  return (
    <Input
      id={id}
      inputMode="numeric"
      pattern="(19|20)[0-9]{2}"
      maxLength={4}
      placeholder="2025"
      value={value ?? ''}
      onChange={(e) => {
        const digits = e.target.value.replace(/\D/g, '').slice(0, 4)
        onChange(digits ? Number(digits) : null)
      }}
    />
  )
}
