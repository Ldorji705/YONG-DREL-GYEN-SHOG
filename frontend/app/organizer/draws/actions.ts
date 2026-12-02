'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, jsonRequest, WorkflowError, type Draw } from '@/lib/api/workflow'

export async function executeDraw(eventId: string, _: { draw?: Draw; message?: string }, fields: FormData): Promise<{ draw?: Draw; message?: string }> {
  // One prize per winner; the order of the fields is the tier order (tier 1 first).
  const parsed = z.object({ eventId: z.uuid(), prizeIds: z.array(z.uuid()).min(1).max(100) })
    .safeParse({ eventId, prizeIds: fields.getAll('prize').map(String).filter(Boolean) })
  if (!parsed.success) return { message: 'Choose a prize for every winner tier.' }
  if (fields.get('confirm') !== 'on') return { message: 'Confirm that the draw should run and be published.' }
  try {
    const draw = await gateway<Draw>('/api/draws', jsonRequest({ ...parsed.data, winnerCount: parsed.data.prizeIds.length }), 'ORGANIZER')
    revalidatePath('/organizer/draws')
    return { draw }
  } catch (error) {
    if (error instanceof WorkflowError && error.status === 409) return { message: 'The draw was refused. Check that each prize is available with enough quantity, that the event has at least as many issued tickets as winner tiers, and that no different draw already exists.' }
    if (error instanceof WorkflowError && error.status === 400) return { message: 'Choose one prize per winner tier.' }
    return { message: 'The draw could not be verified. If publication failed, retry with the same prizes in the same order.' }
  }
}

export async function createPrize(_: string, fields: FormData): Promise<string> {
  const parsed = z.object({
    name: z.string().trim().min(1).max(150),
    description: z.string().trim().max(1000),
    value: z.coerce.number().min(0).max(1e13),
    quantity: z.coerce.number().int().min(1).max(1000),
  }).safeParse(Object.fromEntries(fields))
  if (!parsed.success) return 'Enter a prize name, a value of 0 or more, and a quantity of at least 1.'
  try {
    await gateway('/api/prizes', jsonRequest({ ...parsed.data, description: parsed.data.description || null, status: 'AVAILABLE' }), 'ORGANIZER')
    revalidatePath('/organizer/draws')
    return 'Prize created.'
  } catch {
    return 'The prize could not be created. Try again.'
  }
}
