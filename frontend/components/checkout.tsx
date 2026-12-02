'use client'

import Link from 'next/link'
import { useActionState, useEffect, useState } from 'react'
import { ArrowRight, Minus, Plus } from 'lucide-react'
import { reserveAndOrder, type CheckoutState } from '@/app/lotteries/[id]/actions'

export function Checkout({ eventId, available, price, currency }: { eventId: string; available: number; price: number; currency: string }) {
  const [state, action, pending] = useActionState(reserveAndOrder.bind(null, eventId), {} as CheckoutState)
  const [quantity, setQuantity] = useState(1)
  const [key, setKey] = useState('')
  const [locked, setLocked] = useState(false)
  const storageKey = 'reservation-attempt:' + eventId
  useEffect(() => {
    try {
      const saved = sessionStorage.getItem(storageKey)?.split(':')
      if (saved && /^[a-f0-9-]{36}$/.test(saved[0]) && Number.isSafeInteger(Number(saved[1])) && Number(saved[1]) > 0) {
        setKey(saved[0])
        setQuantity(Number(saved[1]))
        setLocked(true)
        return
      }
    } catch {
      // The server still deduplicates retries in this mounted form.
    }
    setKey(crypto.randomUUID())
  }, [storageKey])
  useEffect(() => {
    if (state.order) {
      try { sessionStorage.removeItem(storageKey) } catch {}
    }
  }, [state.order, storageKey])

  if (state.order) return <><p role="status" data-cy="reservation-confirmation">Order {state.order.status} · Hold expires {new Date(state.expiresAt!).toISOString()}</p>
    <Link className="detail-cta" data-cy="view-order-link" href={`/student/orders/${state.order.id}`}>View order <ArrowRight size={16}/></Link></>

  return <form action={action} onSubmit={() => {
    try { sessionStorage.setItem(storageKey, `${key}:${quantity}`) } catch {}
    setLocked(true)
  }}>
    <input type="hidden" name="key" value={key}/><input type="hidden" name="quantity" value={quantity}/>
    <label htmlFor="quantity">Ticket quantity</label>
    <div className="quantity-control">
      <button type="button" onClick={() => setQuantity(quantity - 1)} disabled={locked || pending || quantity <= 1} aria-label="Remove one ticket"><Minus size={16}/></button>
      <output id="quantity">{quantity}</output>
      <button type="button" onClick={() => setQuantity(quantity + 1)} disabled={locked || pending || quantity >= available} aria-label="Add one ticket"><Plus size={16}/></button>
    </div>
    <div className="total-line"><span>Estimated total</span><strong>{currency} {(quantity * price).toFixed(2)}</strong></div>
    <button className="detail-cta" data-cy="reserve-button" disabled={pending || !key || (!locked && available < quantity)}>{pending ? 'Creating order…' : locked ? 'Retry reservation' : 'Reserve and create order'} <ArrowRight size={16}/></button>
    {state.error && <p className="auth-notice" role="alert" data-cy="reservation-error">{state.error}</p>}
    {state.expiresAt && <p>Hold expires {new Date(state.expiresAt).toISOString()}</p>}
  </form>
}
