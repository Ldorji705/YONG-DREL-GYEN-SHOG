import { describe, expect, it } from 'vitest'
import { isUtcSalesWindowValid, localDateTimeToUtc, localDateTimeToUtcIso, utcDateTimeToLocal } from './event-time'

describe('event time conversion', () => {
  it('converts a Bhutan UTC+6 input to the UTC API value', () => {
    const previousTimezone = process.env.TZ
    process.env.TZ = 'Asia/Thimphu'
    try {
      expect(localDateTimeToUtc('2026-12-01T19:42')).toBe('2026-12-01T13:42:00')
      expect(localDateTimeToUtcIso('2026-12-01T19:42')).toBe('2026-12-01T13:42:00Z')
      expect(utcDateTimeToLocal('2026-12-01T13:42:00')).toBe('2026-12-01T19:42')
    } finally {
      if (previousTimezone === undefined) delete process.env.TZ
      else process.env.TZ = previousTimezone
    }
  })

  it('accepts only a UTC sales window containing now', () => {
    const now = Date.parse('2026-12-01T13:42:00Z')
    expect(isUtcSalesWindowValid('2026-12-01T13:42:00', '2026-12-02T00:00:00', now)).toBe(true)
    expect(isUtcSalesWindowValid('2026-12-01T13:43:00', '2026-12-02T00:00:00', now)).toBe(false)
    expect(isUtcSalesWindowValid('2026-12-01T12:00:00', '2026-12-01T13:42:00', now)).toBe(false)
  })
})
