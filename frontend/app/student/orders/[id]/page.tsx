import { notFound } from 'next/navigation'
import Link from 'next/link'
import { z } from 'zod'
import { PortalLayout } from '@/components/portal-layout'
import { BuyerPaymentQr } from '@/components/payment-qr'
import { ProofForm, StartPayment } from '@/components/proof-form'
import { RetryButton } from '@/components/retry-button'
import { gateway, WorkflowError, type Order, type Payment, type PublishedEvent } from '@/lib/api/workflow'
import { studentRoutes } from '@/lib/portal-nav'

function localTime(value: string) {
  const date = new Date(value.endsWith('Z') || /[+-]\d\d:\d\d$/.test(value) ? value : `${value}Z`)
  return Number.isNaN(date.getTime()) ? 'Time unavailable' : new Intl.DateTimeFormat('en-BT', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
  }).format(date)
}

export default async function OrderPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const orders = await gateway<Order[]>('/api/orders/me', {}, 'USER').catch(() => null)
  const order = orders?.find(item => item.id === id)
  if (orders && !order) notFound()
  const [payments, events] = order ? await Promise.all([
    gateway<Payment[]>(`/api/payments/order/${id}/history`, {}, 'USER').catch(async error => {
      if (error instanceof WorkflowError && error.status === 404) {
        return gateway<Payment>(`/api/payments/order/${id}`, {}, 'USER')
          .then(payment => [payment])
          .catch(fallbackError => fallbackError instanceof WorkflowError && fallbackError.status === 404 ? [] : undefined)
      }
      return undefined
    }),
    gateway<PublishedEvent[]>('/api/events/published').catch(() => []),
  ]) : [null, []]
  const paymentHistory = Array.isArray(payments) ? payments : []
  const paymentUnavailable = payments === undefined
  const payment = paymentHistory.at(-1) ?? null
  const expired = Boolean(order?.expiresAt && Date.parse(order.expiresAt) <= Date.now() &&
    ['AWAITING_PAYMENT', 'AWAITING_VERIFICATION'].includes(order.status))
  const statusLabel = expired ? 'Expired' : order?.status === 'AWAITING_PAYMENT' ? 'Reserved'
    : order?.status === 'AWAITING_VERIFICATION' ? 'Awaiting payment review'
      : order?.status === 'CONFIRMED' ? 'Confirmed' : order?.status === 'FAILED' ? 'Closed' : order?.status
  const statusClass = statusLabel === 'Reserved' ? 'reserved'
    : statusLabel === 'Awaiting payment review' ? 'review'
      : statusLabel === 'Confirmed' ? 'confirmed'
        : statusLabel === 'Expired' || statusLabel === 'Closed' ? 'closed' : 'neutral'
  const eventTitle = order && (order.eventTitle ?? events.find(event => event.id === order.eventId)?.title)
  const totalAmount = order?.totalAmount ?? order?.amount
  return <PortalLayout role="student" eyebrow="STUDENT PORTAL" title="Order details" description="Your reservation and payment information.">
    <main className="portal-content"><Link href="/student/orders" className="back-link">My orders</Link>
      <section className="portal-panel"><h2>{eventTitle ?? (order ? 'Event details not available yet' : 'Order summary')}</h2>
        {!order ? <div role="alert"><p>Order details are temporarily unavailable.</p><RetryButton/></div> : <>
          <p>Reference {order.id}</p>
          <p>Order date: <time>{localTime(order.createdAt)}</time></p>
          {order.quantity != null && <p>Tickets: {order.quantity}</p>}
          {order.currency === 'BTN' && totalAmount != null && <p>Total: BTN {totalAmount.toFixed(2)}</p>}
          {order.expiresAt && <p>Reservation expiry: <time>{localTime(order.expiresAt)}</time></p>}
          <span className={`status-chip status-${statusClass}`}>{statusLabel}</span>
          <Link className="text-link" href={`${studentRoutes.lotteries}/${order.eventId}`}>View lottery</Link>
          {!paymentUnavailable && !paymentHistory.length && <p>No payment attempts yet.</p>}
          {paymentHistory.map((attempt, index) => <div className="payment-history-item" key={attempt.id}>
            <p>Attempt {index + 1} · {attempt.status.replaceAll('_', ' ')} · {attempt.currency === 'BTN' ? `BTN ${attempt.amount.toFixed(2)}` : 'Amount not available in BTN'}</p>
            {attempt.rejectionReason && <p>Review result: {attempt.rejectionReason}</p>}
          </div>)}
          {paymentUnavailable && <p role="alert">Payment history is temporarily unavailable. <RetryButton/></p>}
          {order.status === 'AWAITING_PAYMENT' && payment === null && <StartPayment orderId={id}/>}
          {order.status === 'AWAITING_PAYMENT' && payment?.status === 'PENDING' && !payment.paymentProofId && <>
            <p>Use payment instructions supplied by your organizer. Confirm the amount and recipient with them before transferring funds.</p>
            <BuyerPaymentQr key={payment.id} paymentId={payment.id}/>
            <ProofForm orderId={id}/>
          </>}
        </>}
      </section>
    </main>
  </PortalLayout>
}
