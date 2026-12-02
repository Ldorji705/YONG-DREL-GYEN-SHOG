import Link from 'next/link'
import { ArrowRight, ClipboardCheck, Search, ShieldCheck, Ticket, Trophy, Users } from 'lucide-react'
import { PortalLayout } from '@/components/portal-layout'
import { DrawCalendarWidget, RecentActivityWidget, StudentStats } from '@/components/student-dashboard-widgets'
import { OrganizerDashboardStats } from '@/components/organizer-dashboard-widgets'
import { mockNotice } from '@/lib/events'
import { organizerRoutes, studentRoutes } from '@/lib/portal-nav'

export function StudentDashboard({ organizerAccessRequired = false }: { organizerAccessRequired?: boolean }) {
  return <PortalLayout role="student" eyebrow="STUDENT PORTAL" title="Welcome to your dashboard" description="Your lottery activity, tickets, and draw dates in one place.">
    <main className="portal-content">
      {organizerAccessRequired && <aside className="notice-card portal-access-notice" role="status" data-cy="organizer-access-notice">
        <ShieldCheck aria-hidden="true"/>
        <div><strong>Organizer approval required</strong>
          <p>Pending organizer applications need approval before organizer access is available. If you applied, sign in through the organizer portal to check your application status.</p>
          <Link href="/organizer/login">Check organizer application</Link>
        </div>
      </aside>}
      <div className="portal-content-actions"><Link href={studentRoutes.lotteries} className="gold-link">Explore lotteries <ArrowRight size={15}/></Link></div>
      <StudentStats/>
      <div className="portal-columns">
        <section className="portal-panel"><div className="panel-heading"><div><span className="portal-eyebrow">YOUR PARTICIPATION</span><h2>Recent activity</h2></div><div className="portal-record-links"><Link href={studentRoutes.orders}>My orders</Link><Link href={studentRoutes.tickets}>My tickets <ArrowRight size={14}/></Link></div></div><RecentActivityWidget/></section>
        <section className="portal-panel"><div className="panel-heading"><div><span className="portal-eyebrow">COMING UP</span><h2>Draw calendar</h2></div></div><DrawCalendarWidget/></section>
      </div>
    </main>
  </PortalLayout>
}

const sectionCopy: Record<string, { title: string; eyebrow: string; body: string }> = {
  dashboard: { title: 'Organizer overview', eyebrow: 'WORKSPACE', body: 'A clear view of event operations and payment review.' },
  events: { title: 'Events', eyebrow: 'EVENT MANAGEMENT', body: 'Create and manage lottery events for the CST community.' },
  payments: { title: 'Payment verification', eyebrow: 'MANUAL REVIEW', body: 'Review submitted proof and explicitly verify transferred funds.' },
  draws: { title: 'Draw management', eyebrow: 'FAIR AND TRANSPARENT', body: 'Review draw schedules and publish verified outcomes.' },
  winners: { title: 'Winners', eyebrow: 'PUBLISHED RESULTS', body: 'Manage verified winning records after a completed draw.' },
}

export function OrganizerPortal({ section }: { section: string }) {
  const current = sectionCopy[section] ?? sectionCopy.dashboard
  const dashboard = section === 'dashboard'
  return <PortalLayout role="organizer" activeSection={section} eyebrow={current.eyebrow} title={current.title} description={current.body}>
        {!dashboard && <div className="organizer-toolbar"><div className="demo-flag"><i/> Preview mode</div></div>}
        {dashboard ? <OrganizerDashboardStats/> :
          <div className="organizer-stat-row"><div><Users/><span><small>Active events</small><strong>—</strong></span></div><div><ClipboardCheck/><span><small>Payment proofs awaiting review</small><strong>—</strong></span></div><div><Ticket/><span><small>Confirmed tickets</small><strong>—</strong></span></div></div>}
        <section className="portal-panel organizer-panel"><div className="panel-heading"><div><span className="portal-eyebrow">{current.eyebrow}</span><h2>{section === 'payments' ? 'Review status' : section === 'events' ? 'Your events' : section === 'draws' ? 'Draw schedule' : section === 'winners' ? 'Winner records' : 'Recent activity'}</h2></div></div><div className="empty-panel"><Search/><h3>{dashboard ? 'Your organizer overview' : 'No live organizer records'}</h3><p>{dashboard ? 'The counts above use your events and tenant-scoped orders.' : 'Connect a documented organizer service to load real events and participant records. No payment review or draw action can be completed in preview mode.'}</p>{!dashboard && <Link href={organizerRoutes.events}>Manage your events</Link>}</div></section>
        {section === 'payments' && <div className="policy-note"><ShieldCheck/><p>Before approving a payment, the organizer must personally verify the transfer. This preview intentionally has no approval action and cannot approve any payment.</p></div>}
        {!dashboard && <p className="mock-data-note"><i/>{mockNotice}</p>}
  </PortalLayout>
}
