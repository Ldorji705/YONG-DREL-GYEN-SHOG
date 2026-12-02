'use client'

import { useActionState, useEffect, useState } from 'react'
import { scheduleDraw } from '@/app/organizer/draws/schedule-actions'
import { localDateTimeToUtcIso } from '@/lib/event-time'

export function DrawScheduleForm({ eventId }: { eventId: string }) {
  const [message, action, pending] = useActionState(scheduleDraw.bind(null, eventId), '')
  const [localDateTime, setLocalDateTime] = useState('')
  const [timezone, setTimezone] = useState('your local timezone')
  const [scheduledAt, setScheduledAt] = useState('')

  useEffect(() => {
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
    const offset = -new Date().getTimezoneOffset()
    const sign = offset >= 0 ? '+' : '-'
    const hours = String(Math.floor(Math.abs(offset) / 60)).padStart(2, '0')
    const minutes = String(Math.abs(offset) % 60).padStart(2, '0')
    setTimezone(zone === 'Asia/Thimphu'
      ? 'Bhutan time, UTC+6'
      : `${zone} (UTC${sign}${hours}:${minutes})`)
  }, [])

  return <form className="draw-schedule-form" action={action}>
    <label className="editor-field">
      <span>Draw date and time ({timezone})</span>
      <input type="datetime-local" required value={localDateTime} onChange={event => {
        setLocalDateTime(event.target.value)
        setScheduledAt(localDateTimeToUtcIso(event.target.value))
      }}/>
    </label>
    <input type="hidden" name="scheduledAt" value={scheduledAt}/>
    <button className="detail-cta" disabled={pending || !scheduledAt}>
      {pending ? 'Scheduling…' : 'Schedule draw'}
    </button>
    {message && <p className="editor-message" role="status">{message}</p>}
  </form>
}
