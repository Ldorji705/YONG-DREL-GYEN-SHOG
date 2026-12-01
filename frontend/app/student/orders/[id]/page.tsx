import { notFound } from 'next/navigation'
import Link from 'next/link'
import { z } from 'zod'
import { PageFrame } from '@/components/platform-shell'
import { BuyerPaymentQr } from '@/components/payment-qr'
import { ProofForm, StartPayment } from '@/components/proof-form'
import { gateway, WorkflowError, type Order, type Payment } from '@/lib/api/workflow'

export default async function OrderPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const orders = await gateway<Order[]>('/api/orders/me', {}, 'USER').catch(() => null)
  const order = orders?.find(item => item.id === id)
  if (orders && !order) notFound()
  const payment = order && await gateway<Payment>(`/api/payments/order/${id}`, {}, 'USER').catch(error =>
    error instanceof WorkflowError && error.status === 404 ? null : undefined)
  return <PageFrame><main className="portal-content"><Link href="/student/orders" className="back-link">My orders</Link>
    <section className="portal-panel"><h1>Order summary</h1>
      {!order ? <p role="alert">Order details are temporarily unavailable.</p> : <>
        <p>Order {order.id} · {order.status}</p><Link className="text-link" href={`/lotteries/${order.eventId}`}>View lottery</Link>
        {payment && <p>{payment.currency} {payment.amount.toFixed(2)} · Payment {payment.status}</p>}
        {payment === undefined && <p role="alert">Payment status is temporarily unavailable.</p>}
        {payment?.status === 'REJECTED' && <p>Payment was rejected. Contact the organizer before taking further action.</p>}
        {order.status === 'AWAITING_PAYMENT' && payment === null && <StartPayment orderId={id}/>}
        {order.status === 'AWAITING_PAYMENT' && payment?.status === 'PENDING' && !payment.paymentProofId && <>
          <p>Use payment instructions supplied by your organizer. Confirm the amount and recipient with them before transferring funds.</p>
          <BuyerPaymentQr key={payment.id} paymentId={payment.id}/>
          <ProofForm orderId={id}/>
        </>}
      </>}
    </section></main></PageFrame>
}
