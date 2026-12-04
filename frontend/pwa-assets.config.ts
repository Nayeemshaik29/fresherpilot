import {
  createAppleSplashScreens,
  defineConfig,
  minimal2023Preset,
} from '@vite-pwa/assets-generator/config'

// Generates PWA icons, apple-touch-icon (180x180) and iOS splash screens from public/logo.svg.
export default defineConfig({
  headLinkOptions: { preset: '2023' },
  preset: {
    ...minimal2023Preset,
    appleSplashScreens: createAppleSplashScreens(
      {
        padding: 0.4,
        resizeOptions: { background: '#06302f', fit: 'contain' },
        linkMediaOptions: { log: false, addMediaScreen: true, basePath: '/', xhtml: false },
      },
      ['iPhone 6', 'iPhone 11', 'iPhone 13', 'iPhone 14 Pro', 'iPhone 15 Pro Max', 'iPad Air 9.7"'],
    ),
  },
  images: ['public/logo.svg'],
})
