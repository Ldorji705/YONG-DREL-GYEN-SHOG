'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, WorkflowError } from '@/lib/api/workflow'

export async function submitPrizeClaim(winnerId: string, prizeId: string, _: string) {
  const ids = z.object({ winnerId: z.uuid(), prizeId: z.uuid() }).safeParse({ winnerId, prizeId })
  if (!ids.success) return 'This winner or prize is invalid.'

  try {
    await gateway('/api/claims', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `winner:${winnerId}` },
      body: JSON.stringify(ids.data),
    }, 'USER')
    revalidatePath('/student/winnings')
    return 'Prize claim submitted. Check the status below.'
  } catch (error) {
    if (error instanceof WorkflowError && error.status === 401) return 'Sign in as the winning student to submit a claim.'
    if (error instanceof WorkflowError && [403, 404].includes(error.status)) return 'This prize is not available to your account.'
    if (error instanceof WorkflowError && error.status === 409) {
      // 409 means either a claim already exists or the winner is not verified yet; tell the student which.
      const claims = await gateway<{ winnerId: string }[]>('/api/claims/me', {}, 'USER').catch(() => null)
      if (claims?.some(claim => claim.winnerId === winnerId)) {
        revalidatePath('/student/winnings')
        return 'A claim already exists for this winning ticket. Refresh to see its status.'
      }
      return 'This win has not been verified yet, so it cannot be claimed. Please try again later or contact the organizer.'
    }
    return 'The claim could not be verified. Refresh the page before retrying.'
  }
}
