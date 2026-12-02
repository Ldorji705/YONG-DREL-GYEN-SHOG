import Link from 'next/link'
import { notFound } from 'next/navigation'
import { z } from 'zod'
import { ArrowLeft, ArrowRight, CalendarDays, CircleDollarSign, ShieldCheck, Ticket } from 'lucide-react'
import { LotteryBrowser } from '@/components/lottery-browser'
import { eventAvailability, publishedEvent, publishedEvents, salesOpen, type EventDetails, type TicketAvailability } from '@/lib/api/events'
import { WorkflowError } from '@/lib/api/workflow'
import { readSession } from '@/lib/auth/current-session'
import { Checkout } from './checkout'
import { AvailabilityRefresh } from './availability-refresh'

// These components render page content only. Each route supplies its own frame
// (the public PageFrame or the signed-in PortalLayout) and the base path for links.

export type LotteryViewer = 'guest' | 'student' | 'organizer'
type BackLink = { basePath?: string; backLabel?: string }

function formatDate(date: string) {
  // Event Service sends UTC wall-clock values without an offset.
  return new Intl.DateTimeFormat('en-GB', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'UTC',
  }).format(new Date(date.endsWith('Z') ? date : date + 'Z')) + ' UTC'
}

export async function PublishedLotteries({ basePath = '/lotteries' }: { basePath?: string }) {
  const events = await publishedEvents().catch(() => null)
  return events ? <LotteryBrowser events={events} basePath={basePath}/>
    : <section className="listing-empty"><h2>Lottery listings unavailable</h2><p>Try again shortly.</p></section>
}

export function LotteryDetailState({ title, message, basePath = '/lotteries', backLabel = 'All lotteries' }: { title: string; message: string } & BackLink) {
  return <>
    <Link href={basePath} className="back-link"><ArrowLeft size={15}/> {backLabel}</Link>
    <section className="listing-empty"><Ticket/><h1>{title}</h1><p>{message}</p>
      <Link href={basePath} className="detail-cta">Browse lotteries <ArrowRight size={16}/></Link>
    </section>
  </>
}

/** Loads one published lottery and renders it for the signed-in role (or a guest). */
export async function LotteryDetailView({ id, ...back }: { id: string } & BackLink) {
  if (!z.uuid().safeParse(id).success) notFound()
  const event = await publishedEvent(id).catch((error: unknown) => error instanceof Error ? error : new Error())
  if (event instanceof WorkflowError && event.status === 404) notFound()
  if (event instanceof Error) return <LotteryDetailState title="Event temporarily unavailable" message="We couldn’t load this lottery. Try again shortly." {...back}/>
  const role = (await readSession())?.role
  const viewer: LotteryViewer = role === 'USER' ? 'student' : role === 'ORGANIZER' ? 'organizer' : 'guest'
  const inventory = viewer === 'student' ? await eventAvailability(id).catch(() => undefined) : undefined
  return <LotteryDetail event={event} inventory={inventory} viewer={viewer} {...back}/>
}

export function LotteryDetail({ event, inventory, viewer, basePath = '/lotteries', backLabel = 'All lotteries' }: {
  event: EventDetails
  inventory?: TicketAvailability
  viewer: LotteryViewer
} & BackLink) {
  const student = viewer === 'student'
  const ends = Date.parse(event.endDate.endsWith('Z') ? event.endDate : event.endDate + 'Z')
  const expired = ends <= Date.now()
  const availability = !inventory
    ? student ? 'Temporarily unavailable' : viewer === 'organizer' ? 'Shown to signed-in students' : 'Sign in as a student to check availability'
    : inventory.available === 0 ? 'Sold out' : `${inventory.available} of ${inventory.capacity}`
  const price = event.ticketPrice !== null && event.currency
    ? `${event.currency} ${event.ticketPrice.toFixed(2)}` : 'Unavailable'

  return <>
    <Link href={basePath} className="back-link"><ArrowLeft size={15}/> {backLabel}</Link>
    <section className="detail-banner" style={{ backgroundImage: 'linear-gradient(90deg,#091d30,#38566e)' }}>
      <span>COLLEGE OF SCIENCE AND TECHNOLOGY</span><h1 data-cy="event-detail-title">{event.title}</h1>
    </section>
    <div className="detail-layout"><article className="detail-main">
      <div className="detail-status"><span className={`event-pill ${event.status === 'ACTIVE' && !expired ? 'pill-active' : ''}`}><i/>{event.status}</span>
        {expired && <span>Sales window ended</span>}
      </div>
      <h2>About this lottery</h2>{event.description && <p>{event.description}</p>}
      <div className="detail-info-grid">
        <div><CircleDollarSign/><span><small>Ticket price</small><strong data-cy="event-price">{price}</strong></span></div>
        <div><Ticket/><span><small>Availability</small><strong data-cy="event-availability">{availability}</strong></span></div>
        <div><CalendarDays/><span><small>Sales start</small><strong>{formatDate(event.startDate)}</strong></span></div>
        <div><CalendarDays/><span><small>Sales close</small><strong>{formatDate(event.endDate)}</strong></span></div>
      </div>
      <div className="policy-note"><ShieldCheck/><p>Payment proof is reviewed by the event organizer. Tickets are issued only after the organizer confirms receipt of payment.</p></div>
    </article><aside className="reserve-panel">
      <span className="portal-eyebrow">TICKET AVAILABILITY</span>
      <h2 data-cy="ticket-availability">{availability}</h2>
      {student && salesOpen(event) && <AvailabilityRefresh/>}
      {salesOpen(event) && student && inventory && event.ticketPrice !== null && event.currency
        ? <Checkout eventId={event.id} available={inventory.available} price={event.ticketPrice} currency={event.currency}/>
        : <button className="detail-cta" disabled>Reservations unavailable <ArrowRight size={16}/></button>}
      {viewer === 'guest' && salesOpen(event) && <Link href="/login" className="plain-link">Sign in</Link>}
    </aside></div>
  </>
}
