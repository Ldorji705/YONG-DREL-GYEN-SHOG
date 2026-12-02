import { describe, expect, it } from 'vitest'
import { REFRESH_WINDOW_SECONDS, shouldRefresh } from './refresh'

describe('shouldRefresh', () => {
  const now = 1_000_000
  it('keeps a fresh session as is', () => {
    expect(shouldRefresh({ expiresAt: now + 25 * 60 }, now)).toBe(false)
  })
  it('renews a session in the second half of its life', () => {
    expect(shouldRefresh({ expiresAt: now + REFRESH_WINDOW_SECONDS - 1 }, now)).toBe(true)
    expect(shouldRefresh({ expiresAt: now + 60 }, now)).toBe(true)
  })
})
