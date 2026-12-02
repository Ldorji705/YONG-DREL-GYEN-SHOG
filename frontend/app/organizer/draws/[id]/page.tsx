import Link from 'next/link'
import { notFound } from 'next/navigation'
import { z } from 'zod'
import { PortalLayout } from '@/components/portal-layout'
import { gateway, WorkflowError, type Draw } from '@/lib/api/workflow'
import { DrawEvidence } from '@/components/published-results'
import { DrawReveal } from '@/components/draw-reveal'
import { loadReveal } from '@/components/live-draws'
import { organizerPrizes } from '@/lib/api/prizes'

export default async function DrawPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const draw = await gateway<Draw>(`/api/draws/${id}`, {}, 'ORGANIZER').catch((error: unknown) => error instanceof Error ? error : new Error())
  if (draw instanceof WorkflowError && [403, 404].includes(draw.status)) notFound()
  const [reveal, prizes] = draw instanceof Error ? [null, null]
    : await Promise.all([loadReveal(id).catch(() => null), organizerPrizes().catch(() => null)])
  const prizeNames = new Map(prizes?.map(prize => [prize.id, prize.name]) ?? [])
  return <PortalLayout role="organizer" activeSection="draws" eyebrow="DRAW MANAGEMENT" title="Draw results" description="Review the outcome and public fairness evidence.">
    <div className="organizer-page-content"><Link className="back-link" href="/organizer/draws">Draw management</Link>
    <section className="portal-panel"><h1>Draw results</h1>
      {draw instanceof Error ? <p role="alert">Draw details are temporarily unavailable.</p> : <>
        <p>{draw.status} · {draw.eligibleTicketCount} eligible tickets</p>
        {reveal?.revealAt && <DrawReveal title="Draw result" revealAt={reveal.revealAt} revealed={reveal.revealed}
          winners={reveal.winners.map(winner => ({ ...winner, prizeName: prizeNames.get(winner.prizeId) ?? 'Prize' }))}/>}
      </>}
    </section>
    {!(draw instanceof Error) && reveal?.revealed !== false && <DrawEvidence id={id}/>}</div>
  </PortalLayout>
}
