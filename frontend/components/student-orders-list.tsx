'use client'

import { useMemo, useState } from 'react'
import { useEffect } from 'react'
import Link from 'next/link'
import type { Order, Payment } from '@/lib/api/workflow'
import { RetryButton } from '@/components/retry-button'
import { studentRoutes } from '@/lib/portal-nav'

export type StudentOrderCard = {
  order: Order
  eventTitle: string | null
  payments: Payment[]
  paymentUnavailable: boolean
}

const filters = [
  { id: 'all', label: 'All' },
  { id: 'awaiting', label: 'Awaiting payment' },
  { id: 'confirmed', label: 'Confirmed' },
  { id: 'closed', label: 'Closed' },
] as const

type Filter = typeof filters[number]['id']

function formatLocalTime(value: string) {
  const date = new Date(value.endsWith('Z') || /[+-]\d\d:\d\d$/.test(value) ? value : `${value}Z`)
  return Number.isNaN(date.getTime())
    ? 'Time unavailable'
    : new Intl.DateTimeFormat('en-BT', {
      dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
    }).format(date)
}

function orderStatus(order: Order, payment: Payment | null, now: number) {
  if (payment?.status === 'REJECTED') return { label: 'Rejected', style: 'rejected' }
  if (order.expiresAt && Date.parse(order.expiresAt) <= now &&
      ['AWAITING_PAYMENT', 'AWAITING_VERIFICATION'].includes(order.status)) {
    return { label: 'Expired', style: 'closed' }
  }
  switch (order.status) {
    case 'AWAITING_PAYMENT': return { label: 'Reserved', style: 'reserved' }
    case 'AWAITING_VERIFICATION': return { label: 'Awaiting payment review', style: 'review' }
    case 'CONFIRMED': return { label: 'Confirmed', style: 'confirmed' }
    default: return { label: 'Closed', style: 'closed' }
  }
}

function belongsToFilter(order: Order, payment: Payment | null, filter: Filter, now: number) {
  if (filter === 'all') return true
  if (filter === 'awaiting') return ['AWAITING_PAYMENT', 'AWAITING_VERIFICATION'].includes(order.status) &&
    !(order.expiresAt && Date.parse(order.expiresAt) <= now)
  if (filter === 'confirmed') return order.status === 'CONFIRMED'
  return order.status === 'FAILED' || payment?.status === 'REJECTED' ||
    Boolean(order.expiresAt && Date.parse(order.expiresAt) <= now)
}

function remaining(expiresAt: string, now: number) {
  const expiry = Date.parse(expiresAt)
  if (!Number.isFinite(expiry)) return 'Reservation expiry is unavailable'
  const seconds = Math.max(0, Math.floor((expiry - now) / 1000))
  if (seconds === 0) return 'Reservation expired'
  const hours = Math.floor(seconds / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  const remainder = seconds % 60
  return `Reservation expires in ${hours ? `${hours}h ` : ''}${minutes}m ${remainder}s`
}

export function StudentOrdersList({ orders }: { orders: StudentOrderCard[] }) {
  const [filter, setFilter] = useState<Filter>('all')
  const [now, setNow] = useState(Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [])
  const sortedOrders = useMemo(() => [...orders]
    .filter(({ order, payments }) => belongsToFilter(order, payments.at(-1) ?? null, filter, now))
    .sort((a, b) => Date.parse(b.order.createdAt) - Date.parse(a.order.createdAt)), [filter, now, orders])

  return <>
    <div className="order-filter-tabs" role="group" aria-label="Filter orders">
      {filters.map(item => <button
        key={item.id}
        type="button"
        aria-pressed={filter === item.id}
        onClick={() => setFilter(item.id)}
      >{item.label}</button>)}
    </div>
    {!sortedOrders.length
      ? <div className="orders-empty">
          <h2>{orders.length ? 'No orders in this group' : 'No orders yet'}</h2>
          <p>{orders.length ? 'Choose another filter to see your orders.' : 'Explore lotteries to find one you would like to enter.'}</p>
          {!orders.length && <Link className="gold-link" href={studentRoutes.lotteries}>Explore lotteries</Link>}
        </div>
      : <div className="student-order-list">{sortedOrders.map(({ order, eventTitle, payments, paymentUnavailable }) => {
          const attempts = payments
          const latestPayment = attempts.at(-1) ?? null
          const status = orderStatus(order, latestPayment, now)
          const totalAmount = order.totalAmount ?? order.amount
          return <article className="student-order-card" key={order.id}>
            <div className="student-order-card-heading">
              <div><p className="portal-eyebrow">LOTTERY ORDER</p><h2>{eventTitle ?? 'Event details not available yet'}</h2></div>
              <span className={`status-chip status-${status.style}`}>{status.label}</span>
            </div>
            <dl className="student-order-details">
              <div><dt>Reference</dt><dd>{order.id}</dd></div>
              <div><dt>Order date</dt><dd><time>{formatLocalTime(order.createdAt)}</time></dd></div>
              <div><dt>Tickets</dt><dd>{order.quantity ?? 'Not available yet'}</dd></div>
              <div><dt>Total</dt><dd>{order.currency === 'BTN' && totalAmount != null
                ? `BTN ${totalAmount.toFixed(2)}`
                : latestPayment?.currency === 'BTN'
                  ? `BTN ${latestPayment.amount.toFixed(2)}`
                  : 'Not available yet'}</dd></div>
            </dl>
            {order.expiresAt && ['AWAITING_PAYMENT', 'AWAITING_VERIFICATION'].includes(order.status) &&
              <p className="reservation-countdown" aria-live="polite">{remaining(order.expiresAt, now)}</p>}
            <details className="order-payment-details">
              <summary>Payment and review details</summary>
              {paymentUnavailable
                ? <p role="alert">Payment status is unavailable. <RetryButton/></p>
                : attempts.length
                  ? <div className="payment-history-list">
                      {attempts.map((payment, index) => <div className="payment-history-item" key={payment.id}>
                        <p>Attempt {index + 1} · {payment.status.replaceAll('_', ' ').toLowerCase()}</p>
                        <p>{payment.currency === 'BTN' ? `BTN ${payment.amount.toFixed(2)}` : 'Amount not available in BTN'}</p>
                        {payment.createdAt && <p><time>{formatLocalTime(payment.createdAt)}</time></p>}
                        {payment.paymentProofId && <p>Proof submitted for review.</p>}
                        {payment.rejectionReason && <p>Review result: {payment.rejectionReason}</p>}
                      </div>)}
                    </div>
                  : <p>No payment record has been created yet.</p>}
            </details>
            {status.label === 'Reserved' &&
              <Link className="gold-link order-primary-action" href={`/student/orders/${order.id}`}>Pay or upload proof</Link>}
            {status.label !== 'Reserved' &&
              <Link className="text-link" href={`/student/orders/${order.id}`}>View order details</Link>}
          </article>
        })}</div>}
  </>
}

export function StudentOrdersError() {
  return <section className="portal-panel widget-error" role="alert">
    <h2>Orders could not be loaded</h2>
    <p>Please retry. Your account data has not been changed.</p>
    <RetryButton/>
  </section>
}
