import { PortalLayout } from '@/components/portal-layout'

export default function OrganizerLoading() {
  return <PortalLayout role="organizer" eyebrow="ORGANIZER PORTAL" title="Loading workspace" description="Loading your organizer data.">
    <div className="organizer-page-content" aria-busy="true">
      <p role="status">Loading organizer records…</p>
      <section className="portal-panel portal-skeleton" aria-label="Loading organizer data"/>
    </div>
  </PortalLayout>
}
