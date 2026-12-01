'use server'

import { z } from 'zod'
import { gateway, jsonRequest, WorkflowError, type Draw } from '@/lib/api/workflow'

export async function executeDraw(eventId: string, _: { draw?: Draw; message?: string }, fields: FormData): Promise<{ draw?: Draw; message?: string }> {
  const parsed = z.object({ eventId: z.uuid(), prizeIds: z.array(z.uuid()).min(1).max(100) })
    .safeParse({ eventId, prizeIds: String(fields.get('prizes') ?? '').split(/[\s,]+/).filter(Boolean) })
  if (!parsed.success || fields.get('confirm') !== 'on') return { message: 'Provide prize IDs in tier order and confirm the draw.' }
  try {
    const draw = await gateway<Draw>('/api/draws', jsonRequest({ ...parsed.data, winnerCount: parsed.data.prizeIds.length }), 'ORGANIZER')
    return { draw }
  } catch (error) {
    if (error instanceof WorkflowError && error.status === 409) return { message: 'The event, prizes, or issued tickets are ineligible, or an existing draw differs from this request.' }
    return { message: 'The draw could not be verified. If publication failed, retry with the same prize IDs in the same order.' }
  }
}
