import { notFound } from 'next/navigation'
import Link from 'next/link'
import { z } from 'zod'
import { PaymentReview } from '@/components/payment-review'
import { PageFrame } from '@/components/platform-shell'
import { gateway, WorkflowError, type Payment } from '@/lib/api/workflow'

export default async function Review({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const result = await gateway<Payment>(`/api/payments/review/order/${id}`, {}, 'ORGANIZER').catch((error: unknown) => error instanceof Error ? error : new Error())
  if (result instanceof WorkflowError && [403, 404].includes(result.status)) notFound()
  return <PageFrame><main className="portal-content"><Link className="back-link" href="/organizer/payments">Payment review</Link>
    <section className="portal-panel"><h1>Review payment</h1>
      {result instanceof Error ? <p role="alert">Payment review is temporarily unavailable.</p> : <>
        <p>Order {result.orderId}</p><p>{result.currency} {result.amount.toFixed(2)} · {result.status}</p>
        {result.paymentProofId && <a className="text-link" href={`/api/proofs/${result.paymentProofId}`}>Download submitted proof</a>}
        {result.paymentProofId && result.status === 'PENDING_VERIFICATION' && <PaymentReview orderId={id}/>}
      </>}
    </section></main></PageFrame>
}
