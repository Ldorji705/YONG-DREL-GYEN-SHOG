'use server'

import { z } from 'zod'
import { publishedEvent, salesOpen } from '@/lib/api/events'
import { gateway, jsonRequest, WorkflowError, type Order } from '@/lib/api/workflow'

type Reservation = { id: string; status: string; expiresAt: string }

export type CheckoutState = { order?: Order; expiresAt?: string; error?: string }

export async function reserveAndOrder(eventId: string, _: CheckoutState, fields: FormData): Promise<CheckoutState> {
  const request = z.object({ eventId: z.uuid(), quantity: z.coerce.number().int().min(1), idempotencyKey: z.uuid() })
    .safeParse({ eventId, quantity: fields.get('quantity'), idempotencyKey: fields.get('key') })
  if (!request.success) return { error: 'Choose a valid ticket quantity.' }
  try {
    const event = await publishedEvent(eventId)
    if (!salesOpen(event)) return { error: 'Ticket sales are closed for this lottery.' }

    const reservation = await gateway<Reservation>('/api/ticket-inventory/reservations', jsonRequest(request.data), 'USER')
    if (reservation.status !== 'RESERVED' || Date.parse(reservation.expiresAt) <= Date.now()) {
      return { error: 'This reservation has expired. Start a new reservation.' }
    }
    try {
      const order = await gateway<Order>('/api/orders', jsonRequest({ reservationId: reservation.id }), 'USER')
      return { order, expiresAt: reservation.expiresAt }
    } catch {
      return { expiresAt: reservation.expiresAt, error: 'Your tickets were held, but the order could not be loaded. Retry this same request before the hold expires.' }
    }
  } catch (error) {
    const status = error instanceof WorkflowError ? error.status : 0
    if (status === 401 || status === 403) return { error: 'Sign in as a student to reserve tickets.' }
    if (status === 404 || status === 410) return { error: 'This reservation or lottery is unavailable.' }
    if (status === 409) return { error: 'The reservation conflicts with this request or there are insufficient tickets. Check your orders and refresh availability.' }
    return { error: 'Checkout could not be verified. Retry the same request to recover any existing hold.' }
  }
}
