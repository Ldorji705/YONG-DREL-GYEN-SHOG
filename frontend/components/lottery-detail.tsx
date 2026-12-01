import Link from 'next/link'
import { ArrowLeft, ArrowRight, CalendarDays, CircleDollarSign, ShieldCheck, Ticket } from 'lucide-react'
import { PageFrame } from '@/components/platform-shell'
import { salesOpen, type EventDetails, type TicketAvailability } from '@/lib/api/events'
import { Checkout } from './checkout'
import { AvailabilityRefresh } from './availability-refresh'

function formatDate(date: string) {
  // Event Service sends UTC wall-clock values without an offset.
  return new Intl.DateTimeFormat('en-GB', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'UTC',
  }).format(new Date(date.endsWith('Z') ? date : date + 'Z')) + ' UTC'
}

export function LotteryDetailState({ title, message }: { title: string; message: string }) {
  return <PageFrame active="lotteries"><main className="portal-content">
    <Link href="/lotteries" className="back-link"><ArrowLeft size={15}/> All lotteries</Link>
    <section className="listing-empty"><Ticket/><h1>{title}</h1><p>{message}</p>
      <Link href="/lotteries" className="detail-cta">Browse lotteries <ArrowRight size={16}/></Link>
    </section>
  </main></PageFrame>
}

export function LotteryDetail({ event, inventory, student }: {
  event: EventDetails
  inventory?: TicketAvailability
  student: boolean
}) {
  const ends = Date.parse(event.endDate.endsWith('Z') ? event.endDate : event.endDate + 'Z')
  const expired = ends <= Date.now()
  const availability = !inventory
    ? student ? 'Temporarily unavailable' : 'Sign in as a student to check availability'
    : inventory.available === 0 ? 'Sold out' : `${inventory.available} of ${inventory.capacity}`
  const price = event.ticketPrice !== null && event.currency
    ? `${event.currency} ${event.ticketPrice.toFixed(2)}` : 'Unavailable'

  return <PageFrame active="lotteries"><main className="portal-content">
    <Link href="/lotteries" className="back-link"><ArrowLeft size={15}/> All lotteries</Link>
    <section className="detail-banner" style={{ backgroundImage: 'linear-gradient(90deg,#091d30,#38566e)' }}>
      <span>COLLEGE OF SCIENCE AND TECHNOLOGY</span><h1>{event.title}</h1>
    </section>
    <div className="detail-layout"><article className="detail-main">
      <div className="detail-status"><span className={`event-pill ${event.status === 'ACTIVE' && !expired ? 'pill-active' : ''}`}><i/>{event.status}</span>
        {expired && <span>Sales window ended</span>}
      </div>
      <h2>About this lottery</h2>{event.description && <p>{event.description}</p>}
      <div className="detail-info-grid">
        <div><CircleDollarSign/><span><small>Ticket price</small><strong>{price}</strong></span></div>
        <div><Ticket/><span><small>Availability</small><strong>{availability}</strong></span></div>
        <div><CalendarDays/><span><small>Sales start</small><strong>{formatDate(event.startDate)}</strong></span></div>
        <div><CalendarDays/><span><small>Sales close</small><strong>{formatDate(event.endDate)}</strong></span></div>
      </div>
      <div className="policy-note"><ShieldCheck/><p>Payment proof is reviewed by the event organizer. Tickets are issued only after the organizer confirms receipt of payment.</p></div>
    </article><aside className="reserve-panel">
      <span className="portal-eyebrow">TICKET AVAILABILITY</span>
      <h2>{availability}</h2>
      {student && salesOpen(event) && <AvailabilityRefresh/>}
      {salesOpen(event) && student && inventory && event.ticketPrice !== null && event.currency
        ? <Checkout eventId={event.id} available={inventory.available} price={event.ticketPrice} currency={event.currency}/>
        : <button className="detail-cta" disabled>Reservations unavailable <ArrowRight size={16}/></button>}
      {!student && salesOpen(event) && <Link href="/login" className="plain-link">Sign in</Link>}
    </aside></div>
  </main></PageFrame>
}
