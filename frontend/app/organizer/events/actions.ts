'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, gatewayRequest, jsonRequest, type WorkflowError } from '@/lib/api/workflow'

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
  if (!result.success || (eventId && !z.uuid().safeParse(eventId).success)) return 'Check the title, price, ticket limit, and UTC start and end dates.'
  const now = Date.now()
  const data = result.data
  if (data.status === 'ACTIVE' && !(Date.parse(data.startDate + 'Z') <= now && now < Date.parse(data.endDate + 'Z'))) {
    return 'To publish as active, choose a sales window that includes the current UTC time.'
  }
  if (data.status === 'SCHEDULED' && Date.parse(data.startDate + 'Z') <= now) return 'Scheduled events need a future UTC start time.'
  try {
    if (eventId) {
      const existing = await gateway<{ status: string; tenantId: string }>(`/api/events/${eventId}`, {}, 'ORGANIZER')
      if (!['DRAFT', 'SCHEDULED'].includes(existing.status) || existing.tenantId !== tenantId) return 'Only owned drafts or scheduled events can be edited here.'
    }
    await gateway(eventId ? `/api/events/${eventId}` : '/api/events', jsonRequest({ ...data, ticketPrice: Number(data.ticketPrice) }, eventId ? 'PUT' : 'POST'), 'ORGANIZER')
    revalidatePath('/organizer/events')
    revalidatePath('/lotteries')
    revalidatePath('/')
    return 'Event saved.'
  } catch (error) {
    const status = (error as WorkflowError)?.status
    return status === 403 ? 'The organizer does not own this event or tenant.' : 'Event could not be saved. Check the current event list before retrying.'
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
    if (status === 400 || status === 413) return 'Use a PNG or JPEG up to 512 KB and 1024 × 1024 pixels.'
    return 'The payment QR could not be saved. Check your event access and try again.'
  }
}
