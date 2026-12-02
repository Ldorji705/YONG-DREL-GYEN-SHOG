import Link from 'next/link'
import { Suspense } from 'react'
import { CalendarDays, CheckCircle2, CircleDollarSign, Ticket } from 'lucide-react'
import { RetryButton } from '@/components/retry-button'
import { gateway, type DrawSchedule, type Order, type Ticket as StudentTicket } from '@/lib/api/workflow'
import { studentRoutes } from '@/lib/portal-nav'

function dateLabel(value: string) {
  const date = new Date(value.endsWith('Z') || /[+-]\d\d:\d\d$/.test(value) ? value : `${value}Z`)
  return Number.isNaN(date.getTime())
    ? 'Time unavailable'
    : new Intl.DateTimeFormat('en-BT', {
      dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
    }).format(date)
}

function StatSkeleton() {
  return <article className="stat-card portal-skeleton" aria-label="Loading dashboard data">
    <span/><p/><strong/><small/>
  </article>
}

function StatCard({ label, value, note, icon: Icon }: {
  label: string
  value?: number
  note?: string
  icon: typeof Ticket
}) {
  return <article className="stat-card">
    <span><Icon size={19}/></span>
    <p>{label}</p>
    {value !== undefined
      ? <><strong>{value}</strong>{note && <small>{note}</small>}</>
      : <small>{note ?? 'Not available yet'}</small>}
  </article>
}

async function AwaitingReviewStat() {
  try {
    const orders = await gateway<Order[]>('/api/orders/me', {}, 'USER')
    return <StatCard label="Awaiting payment review" value={orders.filter(order => order.status === 'AWAITING_VERIFICATION').length} icon={CircleDollarSign}/>
  } catch {
    return <article className="stat-card"><span><CircleDollarSign size={19}/></span><p>Awaiting payment review</p><small role="alert">Could not load this data. <RetryButton/></small></article>
  }
}

async function ActiveReservationsStat() {
  try {
    const orders = await gateway<Order[]>('/api/orders/me', {}, 'USER')
    const now = Date.now()
    const count = orders.filter(order =>
      ['AWAITING_PAYMENT', 'AWAITING_VERIFICATION'].includes(order.status) &&
      order.expiresAt != null && Date.parse(order.expiresAt) > now).length
    return <StatCard label="Active reservations" value={count} note="Reservations not yet expired" icon={Ticket}/>
  } catch {
    return <article className="stat-card"><span><Ticket size={19}/></span><p>Active reservations</p><small role="alert">Could not load this data. <RetryButton/></small></article>
  }
}

async function ConfirmedTicketsStat() {
  try {
    const tickets = await gateway<StudentTicket[]>('/api/tickets/me', {}, 'USER')
    return <StatCard label="Confirmed tickets" value={tickets.filter(ticket => ticket.status === 'ISSUED').length} icon={CheckCircle2}/>
  } catch {
    return <article className="stat-card"><span><CheckCircle2 size={19}/></span><p>Confirmed tickets</p><small role="alert">Could not load this data. <RetryButton/></small></article>
  }
}

async function UpcomingDrawsStat() {
  try {
    const draws = await gateway<DrawSchedule[]>('/api/draws/me', {}, 'USER')
    const now = Date.now()
    const count = draws.filter(draw => draw.status === 'SCHEDULED' &&
      draw.scheduledAt != null && Date.parse(draw.scheduledAt) > now).length
    return <StatCard label="Upcoming draws" value={count} note="For your ticketed events" icon={CalendarDays}/>
  } catch {
    return <article className="stat-card"><span><CalendarDays size={19}/></span><p>Upcoming draws</p><small role="alert">Could not load this data. <RetryButton/></small></article>
  }
}

async function RecentActivity() {
  const [ordersResult, ticketsResult] = await Promise.allSettled([
    gateway<Order[]>('/api/orders/me', {}, 'USER'),
    gateway<StudentTicket[]>('/api/tickets/me', {}, 'USER'),
  ])
  if (ordersResult.status === 'rejected' && ticketsResult.status === 'rejected') {
    return <div className="empty-panel" role="alert"><p>Recent activity could not be loaded.</p><RetryButton/></div>
  }

  const entries = [
    ...(ordersResult.status === 'fulfilled' ? ordersResult.value.map(order => ({
      id: `order-${order.id}`, label: `Order ${order.status.toLowerCase().replaceAll('_', ' ')}`,
      date: order.createdAt, href: `/student/orders/${order.id}`,
    })) : []),
    ...(ticketsResult.status === 'fulfilled' ? ticketsResult.value.map(ticket => ({
      id: `ticket-${ticket.id}`, label: `Ticket ${ticket.ticketNumber} issued`,
      date: ticket.issuedAt, href: studentRoutes.tickets,
    })) : []),
  ].sort((a, b) => Date.parse(b.date) - Date.parse(a.date)).slice(0, 5)

  return <>
    {(ordersResult.status === 'rejected' || ticketsResult.status === 'rejected') &&
      <p className="widget-note" role="alert">Some activity is unavailable. <RetryButton/></p>}
    {entries.length
      ? <ul className="activity-list">{entries.map(entry =>
          <li key={entry.id}><Link href={entry.href}>{entry.label}</Link><time>{dateLabel(entry.date)}</time></li>)}</ul>
      : <div className="empty-panel"><Ticket/><h3>No activity yet</h3><p>Your orders and issued tickets will appear here.</p><Link href={studentRoutes.lotteries}>Explore lotteries</Link></div>}
  </>
}

export function StudentStats() {
  return <div className="stats-grid">
    <Suspense fallback={<StatSkeleton/>}><ActiveReservationsStat/></Suspense>
    <Suspense fallback={<StatSkeleton/>}><AwaitingReviewStat/></Suspense>
    <Suspense fallback={<StatSkeleton/>}><ConfirmedTicketsStat/></Suspense>
    <Suspense fallback={<StatSkeleton/>}><UpcomingDrawsStat/></Suspense>
  </div>
}

export function RecentActivityWidget() {
  return <Suspense fallback={<div className="portal-panel portal-skeleton" aria-label="Loading recent activity"/>}>
    <RecentActivity/>
  </Suspense>
}

async function DrawCalendar() {
  const [drawResult, eventsResult] = await Promise.allSettled([
    gateway<DrawSchedule[]>('/api/draws/me', {}, 'USER'),
    gateway<{ id: string; title: string }[]>('/api/events/published'),
  ])
  if (drawResult.status === 'rejected') {
    return <div className="empty-panel compact" role="alert"><CalendarDays/><h3>Draw calendar unavailable</h3><p>Could not load your draw schedule.</p><RetryButton/></div>
  }
  const titles = new Map<string, string>(eventsResult.status === 'fulfilled'
    ? eventsResult.value.map(event => [event.id, event.title])
    : [])
  const upcoming = drawResult.value.filter(draw => draw.status === 'SCHEDULED' &&
      draw.scheduledAt != null && Date.parse(draw.scheduledAt) > Date.now())
      .sort((a, b) => Date.parse(a.scheduledAt ?? '') - Date.parse(b.scheduledAt ?? ''))
  return upcoming.length
    ? <>{eventsResult.status === 'rejected' && <p className="widget-note">Some event names are unavailable.</p>}
      <ul className="draw-calendar-list">{upcoming.map(draw => <li key={draw.drawId}>
          <div><strong>{titles.get(draw.eventId) ?? 'Event details not available yet'}</strong>
            <time>{draw.scheduledAt ? dateLabel(draw.scheduledAt) : 'Date unavailable'}</time></div>
        </li>)}</ul>
    </>
    : <div className="empty-panel compact"><CalendarDays/><h3>No upcoming draws</h3><p>Your scheduled draws will appear here.</p><Link href={studentRoutes.results}>View published results</Link></div>
}

export function DrawCalendarWidget() {
  return <Suspense fallback={<div className="portal-panel portal-skeleton" aria-label="Loading draw calendar"/>}>
    <DrawCalendar/>
  </Suspense>
}
