'use client'

import { useActionState } from 'react'
import { reviewPayment } from '@/app/organizer/payments/[id]/actions'

export function PaymentReview({ orderId }: { orderId: string }) {
  const [message, action, pending] = useActionState(reviewPayment.bind(null, orderId), '')
  return <>
    <form action={action} className="auth-form">
      <button name="decision" value="accept-proof" className="detail-cta" disabled={pending}>Accept submitted proof for review</button>
      <button name="decision" value="reject-proof" className="plain-link" disabled={pending}>Reject submitted proof</button>
    </form>
    <form action={action} className="auth-form">
      <input type="hidden" name="decision" value="approve-payment"/>
      <label><input type="checkbox" name="received" required/> I personally verified receipt in the organizer’s bank records.</label>
      <button className="detail-cta" disabled={pending}>Approve payment</button>
    </form>
    <form action={action} className="auth-form">
      <input type="hidden" name="decision" value="reject-payment"/>
      <label htmlFor="reason">Rejection reason</label><textarea id="reason" name="reason" required maxLength={500}/>
      <button className="detail-cta" disabled={pending}>Reject payment</button>
    </form>
    {pending && <p role="status">Saving review…</p>}
    {message && <p className="auth-notice" role="status">{message}</p>}
  </>
}
