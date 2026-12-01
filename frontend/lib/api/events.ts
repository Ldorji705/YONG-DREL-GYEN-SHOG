import { z } from 'zod'
import { gateway } from './workflow'

const eventResponse = z.object({
  id: z.uuid(),
  title: z.string(),
  description: z.string().nullable(),
  status: z.enum(['SCHEDULED', 'ACTIVE', 'COMPLETED']),
  startDate: z.iso.datetime({ local: true }),
  endDate: z.iso.datetime({ local: true }),
  ticketPrice: z.number().nullable(),
  currency: z.string().nullable(),
})

const availabilityResponse = z.object({
  capacity: z.number().int().nonnegative(),
  reserved: z.number().int().nonnegative(),
  available: z.number().int().nonnegative(),
}).refine(({ capacity, reserved, available }) => capacity - reserved === available)

export type EventDetails = z.infer<typeof eventResponse>
export type TicketAvailability = z.infer<typeof availabilityResponse>
export async function publishedEvents() {
  return eventResponse.array().parse(await gateway('/api/events/published'))
}

export async function publishedEvent(id: string) {
  return eventResponse.parse(await gateway(`/api/events/published/${z.uuid().parse(id)}`))
}

export async function eventAvailability(id: string) {
  return availabilityResponse.parse(await gateway(`/api/ticket-inventory/events/${z.uuid().parse(id)}/availability`, {}, 'USER'))
}

export function salesOpen(event: EventDetails, now = Date.now()) {
  const utc = (date: string) => Date.parse(date.endsWith('Z') ? date : date + 'Z')
  return event.status === 'ACTIVE' && utc(event.startDate) <= now && now < utc(event.endDate)
}
