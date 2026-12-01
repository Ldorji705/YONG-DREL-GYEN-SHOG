'use client'

import { useActionState } from 'react'
import { startPayment, uploadProof } from '@/app/student/orders/[id]/actions'

export function ProofForm({ orderId }: { orderId: string }) {
  const [message, action, pending] = useActionState(uploadProof.bind(null, orderId), '')
  return <form action={action} className="auth-form">
    <label htmlFor="proof-file">Payment proof</label>
    <input id="proof-file" name="file" type="file" accept="image/png,image/jpeg,application/pdf" required/>
    <button type="submit" className="detail-cta" disabled={pending}>{pending ? 'Submitting…' : 'Submit proof'}</button>
    {message && <p className="auth-notice" role="status">{message}</p>}
  </form>
}

export function StartPayment({ orderId }: { orderId: string }) {
  const [message, action, pending] = useActionState(startPayment.bind(null, orderId), '')
  return <form action={action} className="auth-form">
    <button type="submit" className="detail-cta" disabled={pending}>{pending ? 'Loading payment…' : 'View payment amount'}</button>
    {message && <p className="auth-notice" role="status">{message}</p>}
  </form>
}
