import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// GitHub Pages serves project sites under /<repository>/
export default defineConfig({ base: '/fresherpilot/', plugins: [react()] })
