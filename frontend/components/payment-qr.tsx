'use client'

import { useActionState, useState } from 'react'
import { uploadPaymentQr } from '@/app/organizer/events/actions'

const maxBytes = 512 * 1024
const maxSide = 1024

// Mirrors the payment service limits so organizers learn why an image is refused before uploading.
async function qrProblem(file: File) {
  if (!['image/png', 'image/jpeg'].includes(file.type)) return 'Use a PNG or JPEG image.'
  if (file.size > maxBytes) return `This image is ${Math.ceil(file.size / 1024)} KB. The limit is 512 KB — crop the screenshot to just the QR code.`
  try {
    const image = await createImageBitmap(file)
    const { width, height } = image
    image.close()
    if (width > maxSide || height > maxSide) return `This image is ${width} × ${height} pixels. The limit is ${maxSide} × ${maxSide} — crop the screenshot to just the QR code.`
  } catch {
    return 'This image could not be read. Try exporting it again as PNG or JPEG.'
  }
  return ''
}

export function PaymentQrUploader({ eventId, tenantId }: { eventId: string; tenantId: string }) {
  const [notice, action, waiting] = useActionState(uploadPaymentQr.bind(null, eventId, tenantId), '')
  const [problem, setProblem] = useState('')
  return <form action={action} className="editor-form payment-qr-form" onSubmit={submission => { if (problem) submission.preventDefault() }}>
    <label className="editor-field editor-field-full"><span>Bank payment QR image</span><input name="file" type="file" accept="image/png,image/jpeg" required
      onChange={async input => { const file = input.target.files?.[0]; setProblem(file ? await qrProblem(file) : '') }}/></label>
    <p className="editor-help">Choose a PNG or JPEG of just the QR code, up to 512 KB and 1024 × 1024 pixels. Crop full-screen screenshots first. Check the recipient carefully before uploading; each event accepts one QR.</p>
    <button className="detail-cta" disabled={waiting || Boolean(problem)}>{waiting ? 'Uploading…' : 'Save payment QR'}</button>
    {problem && <p className="editor-message" role="alert">{problem}</p>}
    {notice && <p className="editor-message" role="status">{notice}</p>}
  </form>
}

export function BuyerPaymentQr({ paymentId }: { paymentId: string }) {
  const [unavailable, setUnavailable] = useState(false)
  return unavailable ? <p role="status">Payment QR unavailable. Ask the organizer for payment instructions.</p>
    : <img src={`/api/payment-qr/${paymentId}`} alt="Organizer’s bank payment QR code" width={220} height={220}
        onError={() => setUnavailable(true)}/>
}
