'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, gatewayRequest, jsonRequest, type WorkflowError } from '@/lib/api/workflow'

const editableStatuses = ['DRAFT', 'SCHEDULED', 'ACTIVE']

export async function saveEvent(tenantId: string, eventId: string | null, capacity: number | null, _: string, form: FormData) {
  const datetime = z.string().regex(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d{1,9})?)?$/)
  const schema = z.object({
    tenantId: z.uuid(),
    title: z.string().trim().min(1).max(150),
    description: z.string().max(1000),
    startDate: datetime,
    endDate: datetime,
    maxTickets: z.coerce.number().int().min(1).max(2147483647),
    ticketPrice: z.string().regex(/^\d{1,13}(\.\d{1,2})?$/).refine(value => Number(value) >= 0.01),
    currency: z.literal('BTN'),
    status: z.enum(['DRAFT', 'SCHEDULED', 'ACTIVE']),
  }).refine(event => Date.parse(event.endDate + 'Z') > Date.parse(event.startDate + 'Z'))
  const result = schema.safeParse({ ...Object.fromEntries(form.entries()), tenantId, currency: 'BTN',
    ...(capacity === null ? {} : { maxTickets: capacity }) })
  if (!result.success) {
    const startDate = form.get('startDate')
    const endDate = form.get('endDate')
    if (typeof startDate === 'string' && typeof endDate === 'string' &&
        datetime.safeParse(startDate).success && datetime.safeParse(endDate).success &&
        Date.parse(`${endDate}Z`) <= Date.parse(`${startDate}Z`)) {
      return 'The end date and time must be after the start date and time.'
    }
    return 'Check the title, price, ticket limit, and start and end dates.'
  }
  if (eventId && !z.uuid().safeParse(eventId).success) return 'Check the title, price, ticket limit, and start and end dates.'
  const now = Date.now()
  const data = result.data
  if (data.status === 'ACTIVE' && !(Date.parse(data.startDate + 'Z') <= now && now < Date.parse(data.endDate + 'Z'))) {
    const currentUtc = new Date(now).toISOString().slice(0, 16).replace('T', ' ')
    return `Active status requires a UTC sales window containing ${currentUtc} UTC. Start must be at or before that time and end after it.`
  }
  if (data.status === 'SCHEDULED' && Date.parse(data.startDate + 'Z') <= now) return 'Scheduled events need a future start date and time.'
  try {
    if (eventId) {
      const existing = await gateway<{ status: string; tenantId: string }>(`/api/events/${eventId}`, {}, 'ORGANIZER')
      if (existing.tenantId !== tenantId) return 'The organizer does not own this event or tenant.'
      if (!editableStatuses.includes(existing.status)) return 'Completed or cancelled events are locked and cannot be edited.'
      if (data.status === 'DRAFT' && existing.status !== 'DRAFT') return 'A published event cannot go back to draft.'
    }
    await gateway(eventId ? `/api/events/${eventId}` : '/api/events', jsonRequest({ ...data, ticketPrice: Number(data.ticketPrice) }, eventId ? 'PUT' : 'POST'), 'ORGANIZER')
    revalidatePath('/organizer/events')
    revalidatePath('/lotteries')
    revalidatePath('/')
    return 'Event saved.'
  } catch (error) {
    const status = (error as WorkflowError)?.status
    if (status === 403) return 'The organizer does not own this event or tenant.'
    if (status === 409) return 'This change isn’t allowed: the event may be locked, or capacity is below tickets already reserved.'
    return 'Event could not be saved. Check the current event list before retrying.'
  }
}

// Events are never deleted (tickets, payments and draws must stay verifiable); they are completed instead.
export async function completeEvent(eventId: string, tenantId: string, _: string, form: FormData) {
  if (!z.uuid().safeParse(eventId).success || !z.uuid().safeParse(tenantId).success) return 'Invalid event.'
  if (form.get('confirm') !== 'on') return 'Confirm that ticket sales should close now.'
  try {
    const existing = await gateway<{ status: string; tenantId: string }>(`/api/events/${eventId}`, {}, 'ORGANIZER')
    if (existing.tenantId !== tenantId) return 'The organizer does not own this event or tenant.'
    await gateway(`/api/events/${eventId}/complete`, { method: 'POST' }, 'ORGANIZER')
    revalidatePath('/organizer/events')
    revalidatePath('/organizer/draws')
    revalidatePath('/lotteries')
    revalidatePath('/')
    return 'Event marked as completed. Ticket sales are closed and the draw can be run.'
  } catch (error) {
    const status = (error as WorkflowError)?.status
    if (status === 403) return 'The organizer does not own this event or tenant.'
    if (status === 409) return 'Only scheduled or active events whose sales have started can be completed.'
    return 'The event could not be completed. Refresh the event list before retrying.'
  }
}

export async function createOrganization(_: string, form: FormData) {
  const name = z.string().trim().min(1).max(150).safeParse(form.get('name'))
  if (!name.success) return 'Enter an organization name.'
  try {
    await gateway('/api/tenants', jsonRequest({ name: name.data }), 'ORGANIZER')
    revalidatePath('/organizer/events')
    return 'Organization created.'
  } catch (error) {
    return (error as WorkflowError)?.status === 409 ? 'You already have an organization with this name.'
      : 'Could not create the organization. Refresh the list before retrying.'
  }
}

export async function uploadPaymentQr(eventId: string, tenantId: string, _: string, form: FormData) {
  if (!z.uuid().safeParse(eventId).success || !z.uuid().safeParse(tenantId).success) return 'Invalid event.'
  const file = form.get('file')
  if (!(file instanceof File) || !file.size || file.size > 512 * 1024) return 'Choose a PNG or JPEG up to 512 KB.'
  try {
    const event = await gateway<{ status: string; tenantId: string }>(`/api/events/${eventId}`, {}, 'ORGANIZER')
    if (event.tenantId !== tenantId || !['SCHEDULED', 'ACTIVE'].includes(event.status)) return 'Publish the event before uploading its payment QR.'
    const multipart = new FormData()
    multipart.set('file', file)
    await gatewayRequest(`/api/payments/events/${eventId}/payment-qr?tenantId=${tenantId}`,
      { method: 'POST', body: multipart }, 'ORGANIZER')
    return 'Payment QR saved.'
  } catch (error) {
    const status = (error as WorkflowError)?.status
    if (status === 409) return 'This event already has a payment QR.'
    if (status === 400 || status === 413) return 'Use a PNG or JPEG of just the QR code, up to 512 KB and 1024 × 1024 pixels.'
    if (status === 403) return 'You can only add a payment QR to events you own.'
    return 'The payment QR could not be saved. Check your event access and try again.'
  }
}
