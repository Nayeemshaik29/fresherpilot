/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { fileURLToPath, URL } from 'node:url'
import { readFileSync, writeFileSync, existsSync } from 'node:fs'
import { defineConfig, type Plugin } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'

/** Writes the API origin into dist/_headers so the production CSP allows only 'self' + our API. */
function cspApiOrigin(): Plugin {
  return {
    name: 'csp-api-origin',
    apply: 'build',
    closeBundle() {
      const file = 'dist/_headers'
      if (!existsSync(file)) return
      const base = process.env.VITE_API_BASE_URL
      const origin = base ? new URL(base).origin : ''
      writeFileSync(file, readFileSync(file, 'utf8').replace(/ ?__API_ORIGIN__/g, origin ? ` ${origin}` : ''))
    },
  }
}

export default defineConfig({
  plugins: [
    cspApiOrigin(),
    react(),
    tailwindcss(),
    VitePWA({
      // 'prompt': main.tsx applies a waiting update when the app goes to the background (autoUpdate reloads mid-use).
      registerType: 'prompt',
      pwaAssets: { config: true, overrideManifestIcons: true },
      includeAssets: ['logo.svg'],
      manifest: {
        name: 'NoScamBro',
        short_name: 'NoScamBro',
        description: 'Real openings from company career pages, scam checks and free learning for IT freshers.',
        lang: 'en-IN',
        start_url: '/',
        scope: '/',
        display: 'standalone',
        orientation: 'portrait',
        theme_color: '#06302f',
        background_color: '#06302f',
        categories: ['education', 'productivity', 'business'],
      },
      workbox: {
        // Inline the Workbox runtime: handlers register synchronously, and a broken precache list fails loudly
        // (with the default async loader, an error left an 'activated' SW that cached nothing).
        inlineWorkboxRuntime: true,
        // Push + notification-click handlers (public/push-sw.js).
        importScripts: ['push-sw.js'],
        navigateFallback: '/index.html',
        // Never answer API or OAuth navigations with the cached app shell.
        navigateFallbackDenylist: [/^\/api\//, /^\/oauth2\//, /^\/login\/oauth2\//],
        // No 'webmanifest' here: the plugin already precaches the manifest, and a duplicate entry makes Workbox throw.
        // Learning roadmaps are bundled JS chunks, so they are precached here and work offline.
        globPatterns: ['**/*.{js,css,html,svg,png,ico,woff2}'],
      },
      devOptions: { enabled: false },
    }),
  ],
  build: {
    rollupOptions: {
      output: {
        // Libraries every page needs go in their own files: cached across app updates, downloaded in parallel.
        manualChunks(id: string) {
          if (!id.includes('node_modules')) return undefined
          if (/node_modules\/(react|react-dom|scheduler)\//.test(id)) return 'vendor-react'
          if (/node_modules\/(react-router|react-router-dom)\//.test(id)) return 'vendor-router'
          if (/node_modules\/(@tanstack|i18next|react-i18next)\//.test(id)) return 'vendor-data'
          return undefined
        },
      },
    },
  },
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    // Learning content is imported from ../content (shared with the backend).
    fs: { allow: [fileURLToPath(new URL('..', import.meta.url))] },
    // Host header is kept (no changeOrigin), so the backend builds Google redirect URIs on this dev origin.
    proxy: Object.fromEntries(
      ['/api', '/oauth2', '/login/oauth2'].map((p) => [p, process.env.API_PROXY_TARGET ?? 'http://localhost:8080']),
    ),
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
    css: false,
  },
})
