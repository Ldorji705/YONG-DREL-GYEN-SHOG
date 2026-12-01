'use client'

import { useActionState, useState } from 'react'
import { uploadPaymentQr } from '@/app/organizer/events/actions'

export function PaymentQrUploader({ eventId, tenantId }: { eventId: string; tenantId: string }) {
  const [notice, action, waiting] = useActionState(uploadPaymentQr.bind(null, eventId, tenantId), '')
  return <form action={action} className="auth-form">
    <label>Bank payment QR <input name="file" type="file" accept="image/png,image/jpeg" required/></label>
    <p>Check the recipient before uploading. Each event accepts one QR.</p>
    <button className="detail-cta" disabled={waiting}>{waiting ? 'Uploading…' : 'Save payment QR'}</button>
    {notice && <p role="status">{notice}</p>}
  </form>
}

export function BuyerPaymentQr({ paymentId }: { paymentId: string }) {
  const [unavailable, setUnavailable] = useState(false)
  return unavailable ? <p role="status">Payment QR unavailable. Ask the organizer for payment instructions.</p>
    : <img src={`/api/payment-qr/${paymentId}`} alt="Organizer’s bank payment QR code" width={220} height={220}
        onError={() => setUnavailable(true)}/>
}
