import Link from 'next/link'
import { PageFrame } from '@/components/platform-shell'
import { DrawForm } from '@/components/draw-form'
import { organizerEvents } from '@/lib/api/organizer'

export default async function Draws() {
  const groups = await organizerEvents().catch(() => null)
  const events = groups?.flatMap(group => group.events)
    .filter(event => event.status === 'COMPLETED' && Date.parse(event.endDate + 'Z') <= Date.now())
  return <PageFrame><main className="portal-content">
    <Link href="/organizer/dashboard" className="back-link">Organizer dashboard</Link>
    <div className="portal-heading"><h1>Draw management</h1></div>
    {!events ? <p role="alert">Events are temporarily unavailable.</p> : !events.length ? <p>No completed events are ready for draw review.</p>
      : events.map(event => <section className="portal-panel" key={event.id}><h2>{event.title}</h2><DrawForm eventId={event.id}/></section>)}
  </main></PageFrame>
}
