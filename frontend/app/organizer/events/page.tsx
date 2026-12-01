import Link from 'next/link'
import { PaymentQrUploader } from '@/components/payment-qr'
import { EventEditor, OrganizationEditor } from '@/components/event-editor'
import { PageFrame } from '@/components/platform-shell'
import { organizerEvents } from '@/lib/api/organizer'

export default async function OrganizerEvents() {
  const groups = await organizerEvents().catch(() => null)
  return <PageFrame><main className="portal-content">
    <Link href="/organizer/dashboard" className="back-link">Organizer dashboard</Link>
    <div className="portal-heading"><h1>Your events</h1></div>
    {!groups ? <p role="alert">Organizer events are temporarily unavailable.</p> : !groups.length ? <section className="portal-panel"><h2>Set up your organization</h2><OrganizationEditor/></section> : groups.map(({ tenant, events }) =>
      <section className="portal-panel" key={tenant.tenantId}><h2>{tenant.name}</h2>
        {events.map(event => <details key={event.id}><summary>{event.title} · {event.status}</summary>
          {['DRAFT', 'SCHEDULED'].includes(event.status) ? <EventEditor tenantId={tenant.tenantId} event={event}/> : <Link href={`/lotteries/${event.id}`}>View event</Link>}
          {['SCHEDULED', 'ACTIVE'].includes(event.status) && <PaymentQrUploader eventId={event.id} tenantId={tenant.tenantId}/>}
        </details>)}
        <details><summary>Create event</summary><EventEditor tenantId={tenant.tenantId}/></details>
      </section>)}
  </main></PageFrame>
}
