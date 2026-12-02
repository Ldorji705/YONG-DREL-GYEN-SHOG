import { Suspense } from 'react'
import { CalendarDays, ClipboardCheck, Ticket } from 'lucide-react'
import { organizerEvents, organizerTenants } from '@/lib/api/organizer'
import { RetryButton } from '@/components/retry-button'
import { gateway } from '@/lib/api/workflow'

type TenantSummary = { confirmedTicketCount: number; paymentProofsAwaitingReview: number }

function Skeleton() {
  return <div className="organizer-stat-row" aria-label="Loading organizer statistics">
    {Array.from({ length: 3 }, (_, index) => <div className="portal-skeleton" key={index}><span/><strong/></div>)}
  </div>
}

function Stat({ label, value, icon: Icon }: { label: string; value: number; icon: typeof Ticket }) {
  return <div><Icon/><span><small>{label}</small><strong>{value}</strong></span></div>
}

async function ActiveEvents() {
  try {
    const groups = await organizerEvents()
    const count = groups.flatMap(group => group.events).filter(event => event.status === 'ACTIVE').length
    return <Stat label="Active events" value={count} icon={CalendarDays}/>
  } catch {
    return <div><CalendarDays/><span><small>Active events</small><strong className="stat-unavailable">Unavailable</strong><RetryButton/></span></div>
  }
}

async function PaymentReviews() {
  try {
    const tenants = await organizerTenants()
    const summaries = await Promise.all(tenants.map(tenant =>
      gateway<TenantSummary>(`/api/orders/tenant/summary?tenantId=${tenant.tenantId}`, {}, 'ORGANIZER')))
    return <Stat label="Payment proofs awaiting review"
      value={summaries.reduce((total, summary) => total + summary.paymentProofsAwaitingReview, 0)}
      icon={ClipboardCheck}/>
  } catch {
    return <div><ClipboardCheck/><span><small>Payment proofs awaiting review</small><strong className="stat-unavailable">Unavailable</strong><RetryButton/></span></div>
  }
}

async function ConfirmedTickets() {
  try {
    const tenants = await organizerTenants()
    const summaries = await Promise.all(tenants.map(tenant =>
      gateway<TenantSummary>(`/api/orders/tenant/summary?tenantId=${tenant.tenantId}`, {}, 'ORGANIZER')))
    return <Stat label="Confirmed tickets"
      value={summaries.reduce((total, summary) => total + summary.confirmedTicketCount, 0)}
      icon={Ticket}/>
  } catch {
    return <div><Ticket/><span><small>Confirmed tickets</small><strong className="stat-unavailable">Unavailable</strong><RetryButton/></span></div>
  }
}

async function Stats() {
  return <div className="organizer-stat-row">
    <Suspense fallback={<Skeleton/>}><ActiveEvents/></Suspense>
    <Suspense fallback={<Skeleton/>}><PaymentReviews/></Suspense>
    <Suspense fallback={<Skeleton/>}><ConfirmedTickets/></Suspense>
  </div>
}

export function OrganizerDashboardStats() {
  return <Suspense fallback={<Skeleton/>}><Stats/></Suspense>
}
