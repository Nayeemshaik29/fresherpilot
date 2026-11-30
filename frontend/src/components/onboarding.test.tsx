import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import type { ProfileData } from '@/lib/api'
import { ChipInput } from './ChipInput'
import { cleanProfile, emptyProfile, MAX_RESUME_BYTES, validateResume } from '@/lib/profile'
import { ProfileForm } from './ProfileForm'
import { ResumeUpload } from './ResumeUpload'

function Chips({ initial = [] as string[] }) {
  const [v, setV] = useState(initial)
  return <ChipInput label="Skills" values={v} onChange={setV} />
}

describe('ChipInput', () => {
  it('adds on Enter and comma, ignores case-duplicates, removes by button', () => {
    render(<Chips initial={['Java']} />)
    const input = screen.getByLabelText('Skills', { selector: 'input' })
    fireEvent.change(input, { target: { value: 'Docker, java' } })
    fireEvent.keyDown(input, { key: 'Enter' })
    const list = screen.getByRole('list', { name: 'Skills' })
    expect(within(list).getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Java', 'Docker'])
    fireEvent.click(screen.getByRole('button', { name: 'Remove Java' }))
    expect(within(list).getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Docker'])
  })
})

describe('resume validation', () => {
  it('accepts a small PDF and rejects other files or big ones', () => {
    expect(validateResume(new File(['%PDF-'], 'cv.pdf', { type: 'application/pdf' }))).toBeNull()
    expect(validateResume(new File(['x'], 'cv.docx', { type: 'application/msword' }))).toBe('not_pdf')
    const big = new File([new Uint8Array(MAX_RESUME_BYTES + 1)], 'cv.pdf', { type: 'application/pdf' })
    expect(validateResume(big)).toBe('file_too_large')
  })

  it('requires consent before uploading', () => {
    const fetchSpy = vi.fn()
    vi.stubGlobal('fetch', fetchSpy)
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ResumeUpload consentGiven={false} onParsed={() => {}} />
      </QueryClientProvider>,
    )
    fireEvent.change(screen.getByLabelText('Choose PDF', { selector: 'input' }), {
      target: { files: [new File(['%PDF-'], 'cv.pdf', { type: 'application/pdf' })] },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Read my resume' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Please tick the box')
    expect(fetchSpy).not.toHaveBeenCalled()
  })
})

describe('ProfileForm', () => {
  it('cleanProfile trims text and drops empty rows', () => {
    const out = cleanProfile({
      ...emptyProfile(),
      fullName: '  Ravi ',
      headline: '   ',
      projects: [{ name: ' ', description: null, techStack: [], url: null }, { name: 'Blog', description: ' ', techStack: [], url: '' }],
      education: [{ degree: null, field: null, institution: null, startYear: 1800, endYear: null, score: null }],
    })
    expect(out.fullName).toBe('Ravi')
    expect(out.headline).toBeNull()
    expect(out.projects).toEqual([{ name: 'Blog', description: null, techStack: [], url: null }])
    expect(out.education).toEqual([])
  })

  it('submits edited data', () => {
    const onSave = vi.fn<(p: ProfileData) => void>()
    render(<ProfileForm initial={{ ...emptyProfile(), fullName: 'Ravi', skills: ['Java'] }} saving={false} onSave={onSave} />)
    fireEvent.click(screen.getByRole('radio', { name: 'Did internships' }))
    fireEvent.click(screen.getByRole('button', { name: 'Add project' }))
    fireEvent.change(screen.getByLabelText('Project name'), { target: { value: 'Library app' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save profile' }))
    expect(onSave).toHaveBeenCalledTimes(1)
    const saved = onSave.mock.calls[0][0]
    expect(saved.experienceLevel).toBe('INTERN')
    expect(saved.skills).toEqual(['Java'])
    expect(saved.projects[0].name).toBe('Library app')
  })
})
