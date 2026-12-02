'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, jsonRequest, WorkflowError, type Payment } from '@/lib/api/workflow'

export async function reviewPayment(orderId: string, _: string, data: FormData) {
  if (!z.uuid().safeParse(orderId).success) return 'Invalid order.'
  try {
    const payment = await gateway<Payment>(`/api/payments/review/order/${orderId}`, {}, 'ORGANIZER')
    const decision = data.get('decision')
    if ((decision === 'accept-proof' || decision === 'reject-proof') && payment.paymentProofId) {
      await gateway(`/api/payment-proofs/${payment.paymentProofId}?accepted=${decision === 'accept-proof'}`, { method: 'PATCH' }, 'ORGANIZER')
    } else if (decision === 'approve-payment' && data.get('received') === 'on') {
      await gateway(`/api/payments/${payment.id}/manual-approve`, jsonRequest({ transferReceived: true }), 'ORGANIZER')
    } else if (decision === 'reject-payment') {
      const reason = z.string().trim().min(1).max(500).safeParse(data.get('reason'))
      if (!reason.success) return 'Enter a rejection reason.'
      await gateway(`/api/payments/${payment.id}/reject`, jsonRequest({ reason: reason.data }), 'ORGANIZER')
    } else {
      return 'Select a valid review action and attest to receipt before approval.'
    }
    revalidatePath(`/organizer/payments/${orderId}`)
    return decision === 'reject-proof' ? 'Proof rejected. Reject the payment separately to record a reason and update the order.' : 'Review saved. Check the current payment status.'
  } catch (error) {
    if (error instanceof WorkflowError && error.status === 410) return 'The ticket hold for this order expired before it was reviewed, so it can’t be approved. Reject the payment with a reason so the student can order again.'
    if (error instanceof WorkflowError && [409, 422].includes(error.status)) return 'The current proof, order, handoff, or reservation is ineligible for this decision.'
    return 'The review could not be verified. Refresh the current status before retrying.'
  }
}
