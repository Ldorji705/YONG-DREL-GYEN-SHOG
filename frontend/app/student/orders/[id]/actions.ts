'use server'

import { revalidatePath } from 'next/cache'
import { z } from 'zod'
import { gateway, jsonRequest, WorkflowError, type Payment } from '@/lib/api/workflow'

export async function startPayment(orderId: string, _: string, _fields: FormData) {
  if (!z.uuid().safeParse(orderId).success) return 'Invalid order.'
  try {
    await gateway('/api/payments', jsonRequest({ orderId }), 'USER')
    revalidatePath(`/student/orders/${orderId}`)
    return 'Payment details are ready.'
  } catch {
    return 'Payment could not be started. Check your order status and retry.'
  }
}

export async function uploadProof(orderId: string, _: string, fields: FormData) {
  if (!z.uuid().safeParse(orderId).success) return 'Invalid order.'
  const file = fields.get('file')
  if (!(file instanceof File) || !file.size || file.size > 5 * 1024 * 1024) return 'Choose a PDF or image up to 5 MB.'
  try {
    const payment = await gateway<Payment>('/api/payments', jsonRequest({ orderId }), 'USER')
    const multipart = new FormData()
    multipart.set('orderId', new Blob([JSON.stringify(orderId)], { type: 'application/json' }))
    multipart.set('idempotencyKey', orderId)
    multipart.set('file', file)
    const proof = await gateway<{ id: string }>('/api/payment-proofs', { method: 'POST', body: multipart }, 'USER')
    await gateway(`/api/payments/${payment.id}/proof`, jsonRequest({ paymentProofId: proof.id }), 'USER')
    revalidatePath(`/student/orders/${orderId}`)
    return 'Proof submitted for review. Check the current order and payment status below.'
  } catch (error) {
    if (error instanceof WorkflowError && error.status === 409) return 'The proof or order conflicts with an existing submission. Check its current status.'
    return 'Proof submission could not be verified. Retry with the same file to recover a partial submission.'
  }
}
