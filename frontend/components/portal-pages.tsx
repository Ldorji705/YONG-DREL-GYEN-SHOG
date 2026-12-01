import Link from 'next/link'
import { ArrowRight, CalendarDays, CheckCircle2, CircleDollarSign, ClipboardCheck, LayoutDashboard, ListChecks, Search, ShieldCheck, Ticket, Trophy, Users } from 'lucide-react'
import { PageFrame } from '@/components/platform-shell'
import { mockNotice } from '@/lib/events'

const organizerLinks = [
  { href: '/organizer/dashboard', label: 'Overview', icon: LayoutDashboard },
  { href: '/organizer/events', label: 'Events', icon: CalendarDays },
  { href: '/organizer/payments', label: 'Payments', icon: ClipboardCheck },
  { href: '/organizer/draws', label: 'Draw management', icon: ListChecks },
  { href: '/organizer/winners', label: 'Winners', icon: Trophy },
]

export function StudentDashboard() {
  const stats = [{ label: 'Active reservations', value: '—', icon: Ticket }, { label: 'Awaiting payment review', value: '—', icon: CircleDollarSign }, { label: 'Confirmed tickets', value: '—', icon: CheckCircle2 }, { label: 'Upcoming draws', value: '—', icon: CalendarDays }]
  return <PageFrame><main className="portal-content"><div className="portal-heading"><div><p className="portal-eyebrow">STUDENT PORTAL</p><h1>Welcome to your dashboard<span>.</span></h1><p>Your lottery activity, tickets, and draw dates in one place.</p></div><Link href="/lotteries" className="gold-link">Explore lotteries <ArrowRight size={15}/></Link></div><div className="demo-flag"><i/> Preview mode · Student activity data is not connected</div><div className="stats-grid">{stats.map(item => <article className="stat-card" key={item.label}><span><item.icon size={19}/></span><p>{item.label}</p><strong>{item.value}</strong><small>Connect the student API to load your account data.</small></article>)}</div><div className="portal-columns"><section className="portal-panel"><div className="panel-heading"><div><span className="portal-eyebrow">YOUR PARTICIPATION</span><h2>Recent activity</h2></div><div><Link href="/student/orders">My orders</Link> · <Link href="/student/tickets">My tickets <ArrowRight size={14}/></Link></div></div><div className="empty-panel"><Ticket/><h3>No ticket activity to show</h3><p>When you reserve and complete a payment review, your ticket activity will appear here.</p><Link href="/lotteries">Explore current lotteries</Link></div></section><section className="portal-panel"><div className="panel-heading"><div><span className="portal-eyebrow">COMING UP</span><h2>Draw calendar</h2></div></div><div className="empty-panel compact"><CalendarDays/><h3>No upcoming draws</h3><p>Published draw schedules will appear here.</p><Link href="/results">View published results</Link></div></section></div><p className="mock-data-note"><i/>{mockNotice}</p></main></PageFrame>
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
  return <PageFrame><main className="portal-content organizer-layout"><aside className="organizer-sidebar"><p className="portal-eyebrow">ORGANIZER SPACE</p><nav aria-label="Organizer navigation">{organizerLinks.map(item => <Link className={section === item.href.split('/').pop() ? 'selected' : ''} href={item.href} key={item.href}><item.icon size={17}/>{item.label}</Link>)}</nav><div className="organizer-help"><ShieldCheck/><strong>Manual review</strong><p>Payments are never automatically approved.</p></div></aside><section className="organizer-main"><div className="portal-heading"><div><p className="portal-eyebrow">{current.eyebrow}</p><h1>{current.title}<span>.</span></h1><p>{current.body}</p></div><div className="demo-flag"><i/> Preview mode</div></div><div className="organizer-stat-row"><div><Users/><span><small>Active events</small><strong>—</strong></span></div><div><ClipboardCheck/><span><small>Payment proofs awaiting review</small><strong>—</strong></span></div><div><Ticket/><span><small>Confirmed tickets</small><strong>—</strong></span></div></div><section className="portal-panel organizer-panel"><div className="panel-heading"><div><span className="portal-eyebrow">{current.eyebrow}</span><h2>{section === 'payments' ? 'Review status' : section === 'events' ? 'Your events' : section === 'draws' ? 'Draw schedule' : section === 'winners' ? 'Winner records' : 'Recent activity'}</h2></div></div><div className="empty-panel"><Search/><h3>No live organizer records</h3><p>Connect a documented organizer service to load real events and participant records. No payment review or draw action can be completed in preview mode.</p><Link href="/lotteries">Preview public lotteries</Link></div></section>{section === 'payments' && <div className="policy-note"><ShieldCheck/><p>Before approving a payment, the organizer must personally verify the transfer. This preview intentionally has no approval action and cannot approve any payment.</p></div>}<p className="mock-data-note"><i/>{mockNotice}</p></section></main></PageFrame>
}
