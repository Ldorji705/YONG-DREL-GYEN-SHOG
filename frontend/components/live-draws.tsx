import { CalendarClock } from 'lucide-react'
import { DrawReveal } from '@/components/draw-reveal'
import { publishedEvent } from '@/lib/api/events'
import { prizeDetails } from '@/lib/api/prizes'
import { gateway, type DrawRevealResult, type DrawSchedule, type Ticket } from '@/lib/api/workflow'

/** A draw stays on the live board for a day after its reveal, then lives on the normal results list. */
const LIVE_WINDOW_MS = 24 * 60 * 60 * 1000

export function isLive(draw: Pick<DrawSchedule, 'status' | 'revealAt'>, now = Date.now()) {
  const revealAt = draw.revealAt ? Date.parse(draw.revealAt) : Number.NaN
  return draw.status === 'COMPLETED' && Number.isFinite(revealAt) && now - revealAt < LIVE_WINDOW_MS
}

export function loadReveal(drawId: string) {
  return gateway<DrawRevealResult>(`/api/draws/${drawId}/reveal`)
}

function localTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'a time set by the organizer' : new Intl.DateTimeFormat('en-BT', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
  }).format(date)
}

/** Student results page: upcoming draws for their tickets, live countdowns, and fresh reveals. */
export async function StudentLiveDraws() {
  const draws = await gateway<DrawSchedule[]>('/api/draws/me', {}, 'USER').catch(() => null)
  if (!draws?.length) return null
  const now = Date.now()
  const upcoming = draws.filter(draw => draw.status === 'SCHEDULED')
  const live = draws.filter(draw => isLive(draw, now))
  if (!upcoming.length && !live.length) return null

  const [reveals, myTickets] = await Promise.all([
    Promise.all(live.map(draw => loadReveal(draw.drawId).catch(() => null))),
    gateway<Ticket[]>('/api/tickets/me', {}, 'USER').then(tickets => new Set(tickets.map(ticket => ticket.id))).catch(() => new Set<string>()),
  ])
  const prizes = await prizeDetails(reveals.flatMap(reveal => reveal?.winners.map(winner => winner.prizeId) ?? []))
  const titles = new Map(await Promise.all([...new Set(draws.map(draw => draw.eventId))].map(async id =>
    [id, await publishedEvent(id).then(event => event.title).catch(() => null)] as const)))

  return <>
    {upcoming.map(draw => <section className="portal-panel" key={draw.drawId}>
      <p className="portal-eyebrow"><CalendarClock size={13} aria-hidden="true"/> DRAW SCHEDULED</p>
      <h2>{titles.get(draw.eventId) ?? 'Your lottery'}</h2>
      <p>The draw is scheduled for <strong>{draw.scheduledAt ? localTime(draw.scheduledAt) : 'soon'}</strong>.
        When the organizer runs it, a 5-minute countdown starts here and then the winning ticket numbers are revealed.</p>
    </section>)}
    {live.map((draw, index) => {
      const reveal = reveals[index]
      if (!reveal?.revealAt) return null
      return <DrawReveal key={draw.drawId} title={titles.get(draw.eventId) ?? 'Lottery draw'}
        revealAt={reveal.revealAt} revealed={reveal.revealed}
        winners={reveal.winners.map(winner => ({ ...winner,
          prizeName: prizes.get(winner.prizeId)?.name ?? 'Prize', mine: myTickets.has(winner.ticketId) }))}/>
    })}
  </>
}

