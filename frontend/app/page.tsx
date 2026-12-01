import { HomePage } from '@/components/home-page'
import { EventList } from '@/components/event-list'
import { publishedEvents } from '@/lib/api/events'
import { readSession } from '@/lib/auth/current-session'

export default async function Page() {
  const [session, events] = await Promise.all([readSession(), publishedEvents().catch(() => null)])
  return <HomePage signedIn={Boolean(session)} featured={events
    ? <EventList featured events={events.slice(0, 3)}/>
    : <div className="empty-results"><h3>Lottery listings unavailable</h3><p>Try again shortly.</p></div>} />
}
