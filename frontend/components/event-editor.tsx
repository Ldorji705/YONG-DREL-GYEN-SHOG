'use client'

import { useActionState, useEffect, useState, type FormEvent } from 'react'
import { completeEvent, createOrganization, saveEvent } from '@/app/organizer/events/actions'
import type { OwnedEvent } from '@/lib/api/organizer'
import { isUtcSalesWindowValid, localDateTimeInput, localDateTimeToUtc, utcDateTimeToLocal } from '@/lib/event-time'

export function EventEditor({ tenantId, event }: { tenantId: string; event?: OwnedEvent }) {
  const [message, action, pending] = useActionState(saveEvent.bind(null, tenantId, event?.id ?? null, event?.maxTickets ?? null), '')
  const [dateTimes, setDateTimes] = useState({ start: '', end: '' })
  const [timeZone, setTimeZone] = useState('your local timezone')
  const [currentTime, setCurrentTime] = useState('')
  const [clientError, setClientError] = useState('')

  useEffect(() => {
    setDateTimes({
      start: utcDateTimeToLocal(event?.startDate),
      end: utcDateTimeToLocal(event?.endDate),
    })
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
    const offset = -new Date().getTimezoneOffset()
    const sign = offset >= 0 ? '+' : '-'
    const hours = Math.floor(Math.abs(offset) / 60)
    const minutes = Math.abs(offset) % 60
    setTimeZone(zone === 'Asia/Thimphu'
      ? 'Bhutan time, UTC+6'
      : `${zone} (UTC${sign}${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')})`)
    const updateClock = () => setCurrentTime(new Intl.DateTimeFormat(undefined, {
      dateStyle: 'medium', timeStyle: 'medium',
    }).format(new Date()))
    updateClock()
    const interval = window.setInterval(updateClock, 1000)
    return () => window.clearInterval(interval)
  }, [event?.startDate, event?.endDate])

  function validateBeforeSubmit(submission: FormEvent<HTMLFormElement>) {
    const startUtc = localDateTimeToUtc(dateTimes.start)
    const endUtc = localDateTimeToUtc(dateTimes.end)
    if (startUtc && endUtc && Date.parse(`${endUtc}Z`) <= Date.parse(`${startUtc}Z`)) {
      submission.preventDefault()
      setClientError('The end date and time must be after the start date and time.')
      return
    }

    const status = new FormData(submission.currentTarget).get('status')
    if (status === 'ACTIVE' && !isUtcSalesWindowValid(startUtc, endUtc)) {
      submission.preventDefault()
      const now = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date())
      setClientError(`To publish as Active, the start must be now or earlier and the end must be later than now. Current local time: ${now}. Choose 'Publish as scheduled' to open sales at the start time.`)
      return
    }
    setClientError('')
  }

  return <form className="editor-form" action={action} onSubmit={validateBeforeSubmit}>
    <label className="editor-field editor-field-full"><span>Event title</span><input name="title" required maxLength={150} placeholder="e.g. CST community event" defaultValue={event?.title}/></label>
    <label className="editor-field editor-field-full"><span>Description</span><textarea name="description" rows={4} maxLength={1000} placeholder="Describe the event and who can take part." defaultValue={event?.description ?? ''}/></label>
    <div className="editor-field">
      <label htmlFor="event-start-date">Start date and time ({timeZone})</label>
      <input id="event-start-date" name="startDateLocal" type="datetime-local" required value={dateTimes.start} onChange={input => setDateTimes(current => ({ ...current, start: input.target.value }))}/>
      <button className="event-start-now" type="button" onClick={() => setDateTimes(current => ({ ...current, start: localDateTimeInput(new Date()) }))}>Start now</button>
    </div>
    <label className="editor-field"><span>End date and time ({timeZone})</span><input name="endDateLocal" type="datetime-local" required value={dateTimes.end} onChange={input => setDateTimes(current => ({ ...current, end: input.target.value }))}/></label>
    <input type="hidden" name="startDate" value={localDateTimeToUtc(dateTimes.start)}/>
    <input type="hidden" name="endDate" value={localDateTimeToUtc(dateTimes.end)}/>
    <p className="editor-help editor-time-guidance">Current local time: <time>{currentTime || 'Loading…'}</time>. Times are converted to UTC when saved.</p>
    {event?.currency && event.currency !== 'BTN' ? <p>Only BTN events can be edited here.</p> : <>
      <label className="editor-field"><span>Ticket price (BTN)</span><input name="ticketPrice" type="number" min="0.01" step="0.01" required placeholder="0.00" defaultValue={event?.ticketPrice ?? ''}/></label>
      <label className="editor-field"><span>Ticket capacity</span><input name="maxTickets" type="number" min="1" step="1" required disabled={Boolean(event)} placeholder="e.g. 100" defaultValue={event?.maxTickets}/>{event && <small>Capacity cannot be changed after the event is created.</small>}</label>
      <label className="editor-field editor-field-full"><span>Event status</span><select name="status" defaultValue={event?.status ?? 'DRAFT'}>{(!event || event.status === 'DRAFT') && <option value="DRAFT">Save as draft</option>}<option value="SCHEDULED">Publish as scheduled</option><option value="ACTIVE">Publish as active</option></select></label>
      <button className="detail-cta" disabled={pending}>{pending ? 'Saving…' : event ? 'Save event' : 'Create event'}</button>
    </>}
    {clientError && <p className="editor-message" role="alert">{clientError}</p>}
    {message && <p className="editor-message" role="status">{message}</p>}
  </form>
}

export function CompleteEventForm({ eventId, tenantId }: { eventId: string; tenantId: string }) {
  const [message, action, pending] = useActionState(completeEvent.bind(null, eventId, tenantId), '')
  return <form className="editor-form" action={action}>
    <p className="editor-help editor-field-full">Marking the event as completed closes ticket sales now so the draw can run. This can’t be undone, and events are never deleted, so every ticket, payment and draw stays on record.</p>
    <label className="editor-field-full"><input type="checkbox" name="confirm" required/> Close ticket sales and mark this event as completed</label>
    <button className="detail-cta" disabled={pending}>{pending ? 'Completing…' : 'Mark as completed'}</button>
    {message && <p className="editor-message" role="status">{message}</p>}
  </form>
}

export function OrganizationEditor() {
  const [message, action, pending] = useActionState(createOrganization, '')
  return <form className="editor-form organization-editor-form" action={action}>
    <label className="editor-field editor-field-full"><span>Organization name</span><input name="name" required maxLength={150} placeholder="e.g. CST Robotics Club"/></label>
    <button className="detail-cta" disabled={pending}>{pending ? 'Creating…' : 'Create organization'}</button>
    {message && <p className="editor-message" role="status">{message}</p>}
  </form>
}
