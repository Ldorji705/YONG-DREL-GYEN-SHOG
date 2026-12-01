'use client'

import { useActionState } from 'react'
import { createOrganization, saveEvent } from '@/app/organizer/events/actions'
import type { OwnedEvent } from '@/lib/api/organizer'

export function EventEditor({ tenantId, event }: { tenantId: string; event?: OwnedEvent }) {
  const [message, action, pending] = useActionState(saveEvent.bind(null, tenantId, event?.id ?? null, event?.maxTickets ?? null), '')
  return <form className="auth-form" action={action}>
    <label>Title <input name="title" required maxLength={150} defaultValue={event?.title}/></label>
    <label>Description <textarea name="description" maxLength={1000} defaultValue={event?.description ?? ''}/></label>
    <label>Start (UTC) <input name="startDate" type="datetime-local" required defaultValue={event?.startDate.slice(0,16)}/></label>
    <label>End (UTC) <input name="endDate" type="datetime-local" required defaultValue={event?.endDate.slice(0,16)}/></label>
    {event?.currency && event.currency !== 'BTN' ? <p>Only BTN events can be edited here.</p> : <>
      <label>Ticket price (BTN) <input name="ticketPrice" type="number" min="0.01" step="0.01" required defaultValue={event?.ticketPrice ?? ''}/></label>
      <label>Ticket capacity <input name="maxTickets" type="number" min="1" step="1" required disabled={Boolean(event)} defaultValue={event?.maxTickets}/></label>
      <label>Status <select name="status" defaultValue={event?.status ?? 'DRAFT'}><option value="DRAFT">Draft</option><option value="SCHEDULED">Publish as scheduled</option><option value="ACTIVE">Publish as active</option></select></label>
      <button className="detail-cta" disabled={pending}>{pending ? 'Saving…' : event ? 'Save event' : 'Create event'}</button>
    </>}
    {message && <p role="status">{message}</p>}
  </form>
}


export function OrganizationEditor() {
  const [message, action, pending] = useActionState(createOrganization, '')
  return <form className="auth-form" action={action}>
    <label>Organization name <input name="name" required maxLength={150}/></label>
    <button className="detail-cta" disabled={pending}>{pending ? 'Creating…' : 'Create organization'}</button>
    {message && <p role="status">{message}</p>}
  </form>
}
