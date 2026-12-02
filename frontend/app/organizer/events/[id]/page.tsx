import { LotteryDetailView } from '@/components/lottery-detail'
import { PortalLayout } from '@/components/portal-layout'
import { organizerRoutes } from '@/lib/portal-nav'

export default async function OrganizerEventPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  return <PortalLayout role="organizer" activeSection="events" eyebrow="EVENT MANAGEMENT" title="Event details" description="How this published lottery appears to students.">
    <div className="organizer-page-content"><LotteryDetailView id={id} basePath={organizerRoutes.events} backLabel="Your events"/></div>
  </PortalLayout>
}
