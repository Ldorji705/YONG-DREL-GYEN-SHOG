import Link from 'next/link'
import { ArrowRight, CalendarDays, Ticket } from 'lucide-react'
import type { EventDetails } from '@/lib/api/events'

export function EventList({ events, featured = false }: { events: EventDetails[]; featured?: boolean }) {
  if (!events.length) return <section className={featured ? 'empty-results' : 'listing-empty'}><h3>No published lotteries yet</h3></section>
  return <div className={featured ? 'event-grid' : 'listing-grid'}>{events.map(event =>
    <Link href={`/lotteries/${event.id}`} key={event.id} className={featured ? 'event-card' : 'listing-card'}>
      <div className={featured ? 'event-image' : 'listing-image'}><span className="event-pill"><i/>{event.status}</span></div>
      <div className={featured ? 'event-content' : 'listing-body'}>
        <h3>{event.title}</h3>
        {event.description && <p>{event.description}</p>}
        <div className="listing-details"><span><Ticket size={15}/>{event.ticketPrice !== null && event.currency ? `${event.currency} ${event.ticketPrice.toFixed(2)}` : 'Price unavailable'}</span></div>
        <div className="listing-date"><CalendarDays size={15}/> {event.startDate.slice(0,10)} – {event.endDate.slice(0,10)} UTC</div>
        <span className="listing-link">View details <ArrowRight size={15}/></span>
      </div>
    </Link>
  )}</div>
}
