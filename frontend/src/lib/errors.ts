import type { TFunction } from 'i18next'
import { ApiError } from './api'

/** Translated message for an API error code, falling back to the server's own (already user-friendly) text. */
export function errorMessage(t: TFunction, error: unknown): string {
  if (error instanceof ApiError) {
    return t(`errors.${error.code}`, { defaultValue: error.message })
  }
  return t('errors.network')
}
