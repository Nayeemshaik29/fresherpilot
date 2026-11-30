/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'

export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
    VitePWA({
      registerType: 'prompt',
      pwaAssets: { config: true, overrideManifestIcons: true },
      includeAssets: ['logo.svg'],
      manifest: {
        name: 'FresherPilot',
        short_name: 'FresherPilot',
        description: 'Free AI career agent for IT freshers: learn, find jobs, handle recruiter emails.',
        lang: 'en-IN',
        start_url: '/',
        scope: '/',
        display: 'standalone',
        orientation: 'portrait',
        theme_color: '#4f46e5',
        background_color: '#ffffff',
        categories: ['education', 'productivity', 'business'],
      },
      workbox: {
        navigateFallback: '/index.html',
        // Never answer API or OAuth navigations with the cached app shell.
        navigateFallbackDenylist: [/^\/api\//, /^\/oauth2\//, /^\/login\/oauth2\//],
        globPatterns: ['**/*.{js,css,html,svg,png,ico,webmanifest}'],
        runtimeCaching: [
          {
            // Learn content is cached for offline reading (Phase 3).
            urlPattern: ({ url }) => url.pathname.startsWith('/content/'),
            handler: 'StaleWhileRevalidate',
            options: { cacheName: 'learn-content', expiration: { maxEntries: 200 } },
          },
        ],
      },
      devOptions: { enabled: false },
    }),
  ],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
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
