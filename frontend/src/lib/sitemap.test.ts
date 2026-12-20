/// <reference types="node" />
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

const pub = (f: string) => readFileSync(resolve(process.cwd(), 'public', f), 'utf8')

describe('sitemap', () => {
  it('is real XML listing only public pages, and robots.txt points to it', () => {
    const xml = pub('sitemap.xml')
    expect(xml.startsWith('<?xml')).toBe(true)
    const urls = [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1])
    expect(urls.length).toBeGreaterThan(5)
    for (const u of urls) expect(u).toMatch(/^https:\/\/noscambro\.onrender\.com\//)
    for (const private_ of ['/admin', '/profile', '/inbox', '/consent', '/onboarding']) expect(xml).not.toContain(private_)
    expect(pub('robots.txt')).toContain('Sitemap: https://noscambro.onrender.com/sitemap.xml')
  })
})
