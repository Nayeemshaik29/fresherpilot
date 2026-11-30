import { afterEach, describe, expect, it } from 'vitest'
import { getToken, setToken, tokenFromFragment } from './auth'

const JWT = 'eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbmF0dXJl'

describe('auth token handling', () => {
  afterEach(() => setToken(null))

  it('reads a JWT from the OAuth callback fragment', () => {
    expect(tokenFromFragment(`#token=${JWT}`)).toBe(JWT)
  })

  it('rejects missing or malformed tokens', () => {
    expect(tokenFromFragment('')).toBeNull()
    expect(tokenFromFragment('#token=<script>')).toBeNull()
    expect(tokenFromFragment('#other=1')).toBeNull()
  })

  it('stores and clears the token', () => {
    setToken(JWT)
    expect(getToken()).toBe(JWT)
    setToken(null)
    expect(getToken()).toBeNull()
  })
})
