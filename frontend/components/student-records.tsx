import Link from 'next/link'
import { ShieldCheck, Ticket as TicketIcon } from 'lucide-react'
import { PortalLayout } from '@/components/portal-layout'
import { RetryButton } from '@/components/retry-button'
import { prizeDetails } from '@/lib/api/prizes'
import { ClaimForm } from './claim-form'
import { gateway, type DrawSchedule, type PublishedEvent, type Ticket, type Winner } from '@/lib/api/workflow'
import { studentRoutes } from '@/lib/portal-nav'

function localTime(value: string) {
  const date = new Date(value.endsWith('Z') || /[+-]\d\d:\d\d$/.test(value) ? value : `${value}Z`)
  return Number.isNaN(date.getTime()) ? 'Time unavailable' : new Intl.DateTimeFormat('en-BT', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
  }).format(date)
}

export async function StudentRecords({ winnings = false }: { winnings?: boolean }) {
  const [recordsResult, events, claims, drawResult] = await Promise.all([
    winnings
      ? gateway<Winner[]>('/api/winners/me', {}, 'USER').then(value => ({ value })).catch(() => ({ value: null }))
      : gateway<Ticket[]>('/api/tickets/me', {}, 'USER').then(value => ({ value })).catch(() => ({ value: null })),
    gateway<PublishedEvent[]>('/api/events/published').catch(() => null),
    gateway<PrizeClaim[]>('/api/claims/me', {}, 'USER').catch(() => null),
    winnings ? Promise.resolve(null) : gateway<DrawSchedule[]>('/api/draws/me', {}, 'USER').catch(() => null),
  ])
  const records = recordsResult.value
  const tickets = !winnings && records ? records as Ticket[] : []
  const ownWinners = winnings && records ? records as Winner[] : winnings
    ? []
    : await gateway<Winner[]>('/api/winners/me', {}, 'USER').catch(() => null)
  const winningTickets = new Map((ownWinners ?? []).map(winner => [winner.ticketId, winner]))
  const prizes = await prizeDetails(winnings ? (records as Winner[] | null)?.map(record => record.prizeId) ?? [] : [])
  const claimsByWinner = new Map(claims?.map(claim => [claim.winnerId, claim]) ?? [])
  const eventTitles = new Map(events?.map(event => [event.id, event.title]) ?? [])
  const eventStatuses = new Map(events?.map(event => [event.id, event.status]) ?? [])
  const drawsById = new Map(drawResult?.map(draw => [draw.drawId, draw]) ?? [])
  const drawsByEvent = new Map(drawResult?.map(draw => [draw.eventId, draw]) ?? [])

  return <PortalLayout
    role="student"
    eyebrow="STUDENT PORTAL"
    title={winnings ? 'My winnings' : 'My tickets'}
    description={winnings ? 'Your verified winning tickets and prize claims.' : 'Your tickets, grouped by lottery event.'}
  >
    <main className="portal-content">
      {!records
        ? <section className="portal-panel widget-error" role="alert">
            <ShieldCheck/><h2>{winnings ? 'Winnings' : 'Tickets'} could not be loaded</h2><p>Please retry.</p><RetryButton/>
          </section>
        : winnings
          ? !records.length
            ? <div className="orders-empty"><h2>No winnings yet</h2><p>Verified winning tickets will appear here.</p><Link className="gold-link" href={studentRoutes.lotteries}>Explore lotteries</Link></div>
            : <div className="student-winning-list">{(records as Winner[]).map(record => {
                const prize = prizes.get(record.prizeId)
                return <article className="student-winning-card" id={`winner-${record.id}`} key={record.id}>
                  <p className="portal-eyebrow">WINNING TICKET</p>
                  <h2>{prize?.name ?? (record.prizeTier === null ? 'Winning ticket' : `Prize tier ${record.prizeTier}`)}</h2>
                  <p>Ticket {record.ticketId}</p>
                  {prize?.description && <p>{prize.description}</p>}
                  <p>Verified {record.verifiedAt ? localTime(record.verifiedAt) : 'time unavailable'}</p>
                  {claims === null
                    ? <p role="alert">Claim status is unavailable; claim submission is disabled. <RetryButton/></p>
                    : claimsByWinner.has(record.id)
                      ? <p>Claim status: {claimsByWinner.get(record.id)!.status}</p>
                      : <ClaimForm winnerId={record.id} prizeId={record.prizeId}/>}
                  <Link className="text-link" href={`${studentRoutes.results}/${record.drawId}`}>Verify draw</Link>
                </article>
              })}
          </div>
          : <>
              {ownWinners === null && <p className="widget-note" role="alert">Winning status is not available. <RetryButton/></p>}
              {drawResult === null && <p className="widget-note" role="alert">Draw status is not available yet. <RetryButton/></p>}
              {!tickets.length
                ? <div className="orders-empty"><TicketIcon/><h2>No tickets yet</h2><p>Your issued lottery tickets will appear here.</p><Link className="gold-link" href={studentRoutes.lotteries}>Explore lotteries</Link></div>
                : <div className="ticket-event-groups">{newestEventsFirst(tickets).map(eventId => {
                    // Tickets in number order: YG-01, YG-02, … (numeric, so YG-10 comes after YG-09).
                    const eventTickets = tickets.filter(ticket => ticket.eventId === eventId)
                      .sort((a, b) => a.ticketNumber.localeCompare(b.ticketNumber, undefined, { numeric: true }))
                    return <section className="ticket-event-group" key={eventId}>
                      <div className="ticket-event-heading"><p className="portal-eyebrow">LOTTERY EVENT</p><h2>{eventTitles.get(eventId) ?? 'Event details not available yet'}</h2></div>
                      <div className="ticket-card-grid">{eventTickets.map(ticket => {
                        const winner = winningTickets.get(ticket.id)
                        const draw = (ticket.drawId ? drawsById.get(ticket.drawId) : undefined) ?? drawsByEvent.get(eventId)
                        const finished = draw?.status === 'COMPLETED' || ticket.drawStatus === 'COMPLETED'
                        const scheduled = draw?.status === 'SCHEDULED' || ticket.drawStatus === 'SCHEDULED'
                        const eventActive = ['ACTIVE', 'SCHEDULED'].includes(eventStatuses.get(eventId) ?? '')
                        const status = winner ? 'Won' : ticket.status === 'CANCELLED' ? 'Cancelled'
                          : finished ? ownWinners === null ? 'Drawn' : 'Not won'
                            : scheduled || eventActive ? 'Active' : 'Not available yet'
                        const drawId = ticket.drawId ?? draw?.drawId
                        const drawDate = ticket.drawDate ?? draw?.scheduledAt ?? draw?.completedAt
                        return <article className={`lottery-ticket${winner ? ' lottery-ticket-won' : ''}`} key={ticket.id}>
                          <div className="lottery-ticket-main">
                            <p className="portal-eyebrow">{winner ? 'WINNING TICKET' : 'STUDENT TICKET'}</p>
                            <h3>{ticket.ticketNumber}</h3>
                            <span className={`status-chip status-${winner ? 'won' : status === 'Active' ? 'active' : status === 'Drawn' ? 'review' : status === 'Not won' ? 'closed' : 'neutral'}`}>{status}</span>
                            <p>Issued <time>{localTime(ticket.issuedAt)}</time></p>
                            {drawDate && <p>Draw <time>{localTime(drawDate)}</time></p>}
                          </div>
                          <div className="lottery-ticket-actions">
                            <Link className="text-link" href={`/student/orders/${ticket.orderId}`}>View order</Link>
                            {winner
                              ? <Link className="claim-ticket-link" href={`/student/winnings#winner-${winner.id}`}>Claim prize</Link>
                              : finished && drawId
                                ? <Link className="text-link" href={`${studentRoutes.results}/${drawId}`}>Verify draw</Link>
                                : status === 'Not available yet'
                                  ? <span className="widget-note">Draw outcome not available yet</span>
                                  : null}
                          </div>
                        </article>
                      })}</div>
                    </section>
                  })}
                  {!events && <p className="widget-note" role="alert">Event names are unavailable. <RetryButton/></p>}
                </div>}
            </>}
    </main>
  </PortalLayout>
}

/** Event IDs ordered by their most recently issued ticket, so a student's latest lottery is shown first. */
function newestEventsFirst(tickets: Ticket[]) {
  const latest = new Map<string, number>()
  for (const ticket of tickets) {
    const issued = Date.parse(ticket.issuedAt) || 0
    latest.set(ticket.eventId, Math.max(latest.get(ticket.eventId) ?? 0, issued))
  }
  return [...latest.keys()].sort((a, b) => latest.get(b)! - latest.get(a)!)
}

type PrizeClaim = { winnerId: string; status: string }
