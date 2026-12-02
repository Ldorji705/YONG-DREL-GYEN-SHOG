import { PortalLayout } from '@/components/portal-layout'

export default function Loading() {
  return <PortalLayout role="student" eyebrow="STUDENT PORTAL" title="Loading your portal" description="Restoring your account data.">
    <main className="portal-content" aria-busy="true">
      <p role="status">Loading your records…</p>
      <div className="stats-grid">{Array.from({ length: 4 }, (_, index) =>
        <article className="stat-card portal-skeleton" key={index}><span/><p/><strong/><small/></article>)}</div>
      <div className="portal-panel portal-skeleton" aria-label="Loading records"/>
    </main>
  </PortalLayout>
}
