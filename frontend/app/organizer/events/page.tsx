import Link from 'next/link'
import { PaymentQrUploader } from '@/components/payment-qr'
import { CompleteEventForm, EventEditor, OrganizationEditor } from '@/components/event-editor'
import { PortalLayout } from '@/components/portal-layout'
import { organizerEvents } from '@/lib/api/organizer'
import { organizerRoutes } from '@/lib/portal-nav'

export default async function OrganizerEvents() {
  const groups = await organizerEvents().catch(() => null)
  return <PortalLayout role="organizer" activeSection="events" eyebrow="EVENT MANAGEMENT" title="Your events" description="Create and manage lottery events for the CST community.">
    {!groups ? <p role="alert">Organizer events are temporarily unavailable.</p> : !groups.length ? <section className="portal-panel"><h2>Set up your organization</h2><OrganizationEditor/></section> : groups.map(({ tenant, events }) =>
      <section className="portal-panel event-group-panel" key={tenant.tenantId}><h2>{tenant.name}</h2>
        {events.map(event => <details className="event-disclosure" key={event.id}><summary>{event.title} · {event.status}</summary>
          {['DRAFT', 'SCHEDULED', 'ACTIVE'].includes(event.status)
            ? <EventEditor tenantId={tenant.tenantId} event={event}/>
            : <p className="editor-help">{event.status === 'COMPLETED' ? 'Completed' : 'Cancelled'} events are locked for a fair, auditable record.</p>}
          {event.status !== 'DRAFT' && <Link href={`${organizerRoutes.events}/${event.id}`}>View event</Link>}
          {['SCHEDULED', 'ACTIVE'].includes(event.status) && <CompleteEventForm eventId={event.id} tenantId={tenant.tenantId}/>}
          {['SCHEDULED', 'ACTIVE'].includes(event.status) && <PaymentQrUploader eventId={event.id} tenantId={tenant.tenantId}/>}
        </details>)}
        <details className="event-disclosure event-create-disclosure"><summary>Create a new event</summary><EventEditor tenantId={tenant.tenantId}/></details>
      </section>)}
  </PortalLayout>
}
