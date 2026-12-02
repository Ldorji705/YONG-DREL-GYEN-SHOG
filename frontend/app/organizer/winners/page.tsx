import Link from 'next/link'
import { Trophy } from 'lucide-react'
import { PortalLayout } from '@/components/portal-layout'
import { RetryButton } from '@/components/retry-button'
import { organizerEvents } from '@/lib/api/organizer'
import { organizerPrizes } from '@/lib/api/prizes'
import { gateway } from '@/lib/api/workflow'

export const metadata = { title: 'Winners | Yongdrel Gyenshog' }

type OrganizerWinner = {
  drawId: string; eventId: string; completedAt: string | null; prizeTier: number
  ticketId: string; prizeId: string; winnerName: string | null; winnerEmail: string | null
}

function localTime(value: string | null) {
  const date = value ? new Date(value) : null
  return !date || Number.isNaN(date.getTime()) ? 'Time unavailable' : new Intl.DateTimeFormat('en-BT', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
  }).format(date)
}

export default async function OrganizerWinners() {
  const [winners, groups, prizes] = await Promise.all([
    gateway<OrganizerWinner[]>('/api/draws/organizer/winners', {}, 'ORGANIZER').catch(() => null),
    organizerEvents().catch(() => null),
    organizerPrizes().catch(() => null),
  ])
  const eventTitles = new Map(groups?.flatMap(group => group.events).map(event => [event.id, event.title]) ?? [])
  const prizeNames = new Map(prizes?.map(prize => [prize.id, prize.name]) ?? [])
  const draws = [...Map.groupBy(winners ?? [], winner => winner.drawId).values()]

  return <PortalLayout role="organizer" activeSection="winners" eyebrow="PUBLISHED RESULTS" title="Winners" description="Winning students from your completed draws.">
    <div className="organizer-page-content">
      <Link href="/organizer/dashboard" className="back-link">Organizer overview</Link>
      {winners === null
        ? <p role="alert">Winners are temporarily unavailable. <RetryButton/></p>
        : !draws.length
          ? <section className="portal-panel"><div className="empty-panel"><Trophy/><h3>No winners yet</h3>
              <p>Winners appear here after you run and publish a draw for a completed event.</p>
              <Link href="/organizer/draws">Go to draw management</Link></div></section>
          : draws.map(rows => <section className="portal-panel" key={rows[0].drawId}>
              <span className="portal-eyebrow">DRAWN {localTime(rows[0].completedAt).toUpperCase()}</span>
              <h2>{eventTitles.get(rows[0].eventId) ?? 'Lottery event'}</h2>
              <ol className="prize-list">{rows.toSorted((a, b) => a.prizeTier - b.prizeTier).map(winner => <li key={winner.ticketId}>
                <strong>Tier {winner.prizeTier} · {prizeNames.get(winner.prizeId) ?? 'Prize'}</strong>
                <br/>{winner.winnerName ?? winner.winnerEmail ?? 'Name unavailable'}
                {winner.winnerName && winner.winnerEmail && <> · <small>{winner.winnerEmail}</small></>}
                <br/><small>Ticket ref {winner.ticketId.slice(0, 8).toUpperCase()}</small>
              </li>)}</ol>
              <Link className="text-link" href={`/organizer/draws/${rows[0].drawId}`}>Draw fairness evidence</Link>
            </section>)}
    </div>
  </PortalLayout>
}
