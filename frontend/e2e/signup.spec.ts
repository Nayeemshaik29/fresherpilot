import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { expect, test } from '@playwright/test'
import { mockApi } from './mock-api'

const RESUME = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures', 'resume.pdf')

test('new user signs in, uploads a resume, reviews and saves the profile', async ({ page }) => {
  const api = await mockApi(page)

  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Real jobs. No scams, bro.' })).toBeVisible()
  await page.getByRole('link', { name: 'Sign in' }).first().click()

  await expect(page.getByRole('link', { name: 'Continue with Google' })).toHaveAttribute('href', '/oauth2/authorization/google')
  await page.getByRole('button', { name: 'Sign in (dev)' }).click()

  await expect(page.getByText('Finish your profile')).toBeVisible()
  await page.getByRole('link', { name: 'Continue' }).click()

  await expect(page.getByRole('heading', { name: 'Upload your resume' })).toBeVisible()
  await page.locator('#resume-file').setInputFiles(RESUME)
  await expect(page.getByText('resume.pdf')).toBeVisible()

  // Consent is required before anything is sent.
  await page.getByRole('button', { name: 'Read my resume' }).click()
  await expect(page.getByRole('alert')).toContainText('tick the box')
  await page.getByRole('checkbox').click()
  await page.getByRole('button', { name: 'Read my resume' }).click()

  await expect(page.getByRole('heading', { name: 'Check your profile' })).toBeVisible()
  await expect(page.getByLabel('Full name')).toHaveValue('Priya Sharma')
  const skillInput = page.getByRole('textbox', { name: 'Skills' })
  await skillInput.fill('Docker')
  await skillInput.press('Enter')
  await page.getByRole('button', { name: 'Remove PostgreSQL' }).click()
  await page.getByRole('button', { name: 'Save profile' }).click()

  await expect(page.getByRole('heading', { name: 'Today', exact: true })).toBeVisible()
  await expect(page.getByText('Finish your profile')).toHaveCount(0)
  expect(api.savedBody?.skills).toEqual(['Java', 'Spring Boot', 'Docker'])

  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Profile' }).click()
  await expect(page.getByRole('list', { name: 'Skills' })).toContainText('Docker')
})

test('non-PDF files are rejected before upload', async ({ page }) => {
  await mockApi(page)
  await page.goto('/signin')
  await page.getByRole('button', { name: 'Sign in (dev)' }).click()
  await page.getByRole('link', { name: 'Continue' }).click()
  await page.locator('#resume-file').setInputFiles({ name: 'resume.docx', mimeType: 'application/msword', buffer: Buffer.from('x') })
  await expect(page.getByRole('alert')).toContainText('not a PDF')
  await expect(page.getByRole('button', { name: 'Read my resume' })).toBeDisabled()
})

test('layout respects the bottom nav and has large tap targets', async ({ page }) => {
  await mockApi(page)
  await page.goto('/')
  const links = page.getByRole('navigation', { name: 'Main' }).getByRole('link')
  await expect(links).toHaveCount(5)
  for (const box of await links.evaluateAll((els) => els.map((e) => e.getBoundingClientRect().height))) {
    expect(box).toBeGreaterThanOrEqual(48)
  }
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow).toBeLessThanOrEqual(0)
})
