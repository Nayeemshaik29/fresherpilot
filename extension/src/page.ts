import { fillForm, isVisible } from './fill'
import { readJob } from './job'
import { isNaukriProfile, refreshHeadline } from './naukri'

/** Injected into the tab the user clicked on (isolated world), then called once by the popup. */
const tools = {
  fill: fillForm,
  readJob,
  refreshNaukri: () => (isNaukriProfile(location.href) ? refreshHeadline(isVisible) : Promise.resolve('manual' as const)),
}

export type PageTools = typeof tools

globalThis.fresherpilot = tools
