import i18n from 'i18next'
import { Component, type ErrorInfo, type ReactNode } from 'react'

/** Last line of defence: a crash while drawing a page shows this instead of a blank screen. */
export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Render error', error, info.componentStack)
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <main role="alert" className="mx-auto flex min-h-dvh max-w-md flex-col items-center justify-center gap-4 p-6 text-center">
        <h1 className="text-3xl font-extrabold tracking-tight">{i18n.t('errors.crashTitle')}</h1>
        <p className="text-muted-foreground">{i18n.t('errors.crashBody')}</p>
        <button
          type="button"
          className="h-12 w-full rounded-xl border-2 border-[#031a19] bg-[#c8ff2e] px-4 text-base font-bold text-[#031a19]"
          onClick={() => window.location.reload()}
        >
          {i18n.t('errors.crashReload')}
        </button>
        <a className="underline" href="/">{i18n.t('notFound.home')}</a>
      </main>
    )
  }
}
