import { notFound } from 'next/navigation'
import Link from 'next/link'
import { z } from 'zod'
import { PaymentReview } from '@/components/payment-review'
import { PortalLayout } from '@/components/portal-layout'
import { gateway, WorkflowError, type Payment } from '@/lib/api/workflow'
import { organizerRoutes } from '@/lib/portal-nav'

function statusGuidance(payment: Payment) {
  if (payment.status === 'CONFIRMED') return 'This payment is approved. The student’s tickets are issued.'
  if (payment.status === 'REJECTED') return 'This payment was rejected. The student can start a new payment attempt.'
  if (!payment.paymentProofId) return 'The student started a payment but has not uploaded proof yet. There is nothing to approve until proof is submitted.'
  if (payment.status !== 'PENDING_VERIFICATION') return `This payment is ${payment.status.replaceAll('_', ' ').toLowerCase()} and cannot be reviewed now.`
  return null
}

export default async function Review({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const result = await gateway<Payment>(`/api/payments/review/order/${id}`, {}, 'ORGANIZER').catch((error: unknown) => error instanceof Error ? error : new Error())
  const guidance = !(result instanceof Error) && statusGuidance(result)
  return <PortalLayout role="organizer" activeSection="payments" eyebrow="MANUAL REVIEW" title="Review payment" description="Verify proof and transfer details before making a decision.">
    <div className="organizer-page-content"><Link className="back-link" href={organizerRoutes.payments}>Payment review</Link>
    <section className="portal-panel"><h1>Review payment</h1>
      <p>Order {id}</p>
      {result instanceof WorkflowError && result.status === 404
        ? <p role="status">No payment has been submitted for this order yet. The student must start the payment and upload proof of transfer. Once they do, the review actions will appear here.</p>
        : result instanceof WorkflowError && result.status === 403
          ? <p role="alert">This order belongs to an event you don’t manage.</p>
          : result instanceof Error ? <p role="alert">Payment review is temporarily unavailable.</p> : <>
            <p>{result.currency} {result.amount.toFixed(2)} · {result.status.replaceAll('_', ' ')}</p>
            {result.paymentProofId && <a className="text-link" href={`/api/proofs/${result.paymentProofId}`}>Download submitted proof</a>}
            {guidance ? <p role="status">{guidance}</p> : <>
              <ol className="editor-help">
                <li>Download the proof and check it against your bank records.</li>
                <li>Accept the submitted proof.</li>
                <li>Tick the confirmation box and approve the payment. Or reject it with a reason.</li>
              </ol>
              <PaymentReview orderId={id}/>
            </>}
          </>}
    </section></div>
  </PortalLayout>
}
