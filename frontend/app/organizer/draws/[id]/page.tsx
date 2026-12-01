import Link from 'next/link'
import { notFound } from 'next/navigation'
import { z } from 'zod'
import { PageFrame } from '@/components/platform-shell'
import { gateway, WorkflowError, type Draw } from '@/lib/api/workflow'

export default async function DrawPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const draw = await gateway<Draw>(`/api/draws/${id}`, {}, 'ORGANIZER').catch((error: unknown) => error instanceof Error ? error : new Error())
  if (draw instanceof WorkflowError && [403, 404].includes(draw.status)) notFound()
  return <PageFrame><main className="portal-content"><Link className="back-link" href="/organizer/draws">Draw management</Link>
    <section className="portal-panel"><h1>Draw results</h1>
      {draw instanceof Error ? <p role="alert">Draw details are temporarily unavailable.</p> : <>
        <p>{draw.status} · {draw.eligibleTicketCount} eligible tickets</p>
        <ol>{draw.winners.map(winner => <li key={winner.ticketId}>Tier {winner.selectionOrder} · Ticket {winner.ticketId} · Prize {winner.prizeId}</li>)}</ol>
        <Link className="text-link" href={`/results/${id}`}>Fairness evidence</Link>
      </>}
    </section></main></PageFrame>
}
