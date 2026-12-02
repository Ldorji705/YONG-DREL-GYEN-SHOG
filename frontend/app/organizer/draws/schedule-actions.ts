'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, jsonRequest, WorkflowError } from '@/lib/api/workflow'

export async function scheduleDraw(eventId: string, _: string, form: FormData) {
  const scheduledAt = z.string().regex(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/)
    .safeParse(form.get('scheduledAt'))
  if (!z.uuid().safeParse(eventId).success || !scheduledAt.success) {
    return 'Choose a valid draw date and time.'
  }
  if (Date.parse(scheduledAt.data) <= Date.now()) {
    return 'The draw date and time must be in the future.'
  }
  try {
    await gateway('/api/draws/schedules', jsonRequest({ eventId, scheduledAt: scheduledAt.data }), 'ORGANIZER')
    revalidatePath('/organizer/draws')
    revalidatePath('/student/dashboard')
    revalidatePath('/student/tickets')
    return 'Draw scheduled.'
  } catch (error) {
    if (error instanceof WorkflowError && error.status === 409) {
      return 'A draw is already scheduled for this event.'
    }
    return 'The draw could not be scheduled. Check the event and try again.'
  }
}
