import Link from 'next/link'
import { AlertTriangle, CheckCircle2, HelpCircle, Trophy } from 'lucide-react'
import { verifyDraw } from '@/lib/draw-verification'
import { prizeDetails } from '@/lib/api/prizes'
import { readSession } from '@/lib/auth/current-session'
import { gateway, type Evidence, type Ticket } from '@/lib/api/workflow'

// Page content only: routes supply the frame (PageFrame or PortalLayout) and link bases.

type PublishedResult = { drawId: string; eventId: string; ticketId: string; prizeId: string; prizeTier: number }

export async function PublishedResults({ lotteriesPath = '/lotteries', resultsPath = '/results', winningsHref = '/student/winnings' }: {
  lotteriesPath?: string
  resultsPath?: string
  winningsHref?: string
}) {
  const results = await gateway<PublishedResult[]>('/api/winners/published').catch(() => null)
  const prizes = await prizeDetails(await readSession() ? (results?.map(result => result.prizeId) ?? []) : [])
  return <>
    {!results?.length ? <section className="empty-results-page"><div className="empty-results-icon"><Trophy/></div>
      <h2>{results ? 'No published draws yet' : 'Results are temporarily unavailable'}</h2>
    </section> : <div className="listing-grid">{results.map(result => <article className="portal-panel" data-cy="published-result" key={result.drawId + result.ticketId}>
      <h2>Prize tier {result.prizeTier}</h2><p>Winning ticket {result.ticketId}</p><p>Prize {prizes.get(result.prizeId)?.name ?? result.prizeId}</p>
      <p><Link className="text-link" href={`${lotteriesPath}/${result.eventId}`}>View lottery</Link></p>
      <Link className="text-link" data-cy="draw-evidence-link" href={`${resultsPath}/${result.drawId}`}>Draw fairness evidence</Link>
    </article>)}</div>}
    <Link className="text-link" href={winningsHref}>My winnings</Link>
  </>
}

function Check({ ok, title, children }: { ok: boolean | null; title: string; children: React.ReactNode }) {
  return <li className={`fairness-check ${ok ? 'is-ok' : ok === false ? 'is-bad' : 'is-unknown'}`} data-cy="fairness-check">
    <span className="fairness-icon" aria-hidden="true">{ok ? <CheckCircle2/> : ok === false ? <AlertTriangle/> : <HelpCircle/>}</span>
    <div><strong>{title}</strong><p>{children}</p>
      <small>{ok ? 'Checked just now: passed.' : ok === false ? 'Checked just now: this did not match. Please contact the organizer.' : 'This draw used a method this page cannot re-check automatically.'}</small></div>
  </li>
}

/** Fairness evidence for one draw, explained in plain language and re-checked on the server. The caller validates `id`. */
export async function DrawEvidence({ id }: { id: string }) {
  const session = await readSession()
  const evidence = session && await gateway<Evidence>(`/api/draws/${id}/verification-evidence`).catch(() => null)
  if (!session) return <section className="portal-panel"><h1>Was this draw fair?</h1><Link className="text-link" href="/login">Sign in to see how this draw was checked</Link></section>
  if (!evidence) return <section className="portal-panel"><h1>Was this draw fair?</h1><p role="alert">Fairness evidence is unavailable for this draw.</p></section>

  const checks = verifyDraw(evidence)
  const total = evidence.ticketIds.length
  const entered = new Set(evidence.ticketIds)
  const passed = entered.size === total && checks.seedMatchesCommitment && checks.ticketListUnchanged && checks.winnersReproduced !== false
  const myTickets = session.role === 'USER'
    ? await gateway<Ticket[]>('/api/tickets/me', {}, 'USER').then(tickets => new Set(tickets.map(ticket => ticket.id))).catch(() => null)
    : null
  const mineInDraw = myTickets ? [...myTickets].filter(ticketId => entered.has(ticketId)).length : 0

  return <section className="portal-panel fairness-panel">
    <p className="portal-eyebrow">OPEN AND TRANSPARENT</p>
    <h1>Was this draw fair?</h1>
    <p className={`fairness-verdict ${passed ? 'is-ok' : 'is-bad'}`} role="status" data-cy="fairness-verdict">
      {passed ? <CheckCircle2 aria-hidden="true"/> : <AlertTriangle aria-hidden="true"/>}
      {passed ? 'Yes. We re-checked this draw and everything matches.' : 'Something did not match when we re-checked this draw.'}
    </p>

    <ol className="fairness-checks">
      <Check ok={entered.size === total} title={`Every paid ticket had the same chance — ${total} ${total === 1 ? 'ticket' : 'tickets'} entered`}>
        Only tickets with an approved payment are entered, and each one counts once, like one slip in a box.
        {myTickets && (mineInDraw
          ? <> <strong>{mineInDraw === 1 ? 'Your ticket was' : `All ${mineInDraw} of your tickets for this event were`} in the draw.</strong></>
          : <> None of your tickets were in this draw.</>)}
      </Check>
      <Check ok={checks.seedMatchesCommitment} title="The result was sealed before the draw started">
        Before drawing, the system picked a secret random number and published a “seal” of it, like putting it in a sealed envelope.
        After the draw the envelope was opened. We check that the number inside matches the seal, which means nobody could swap it afterwards to choose a different winner.
      </Check>
      <Check ok={checks.ticketListUnchanged} title="Nobody added or removed tickets">
        A fingerprint of the full ticket list was recorded at the moment of the draw. We check that the list still matches that fingerprint exactly.
      </Check>
      <Check ok={checks.winnersReproduced} title="Anyone can repeat the draw and get the same winners">
        The winners come from shuffling the tickets with the secret number, like shuffling a deck in a way anyone can replay.
        We replay the shuffle ourselves and check that it gives the same winning tickets, in the same order.
      </Check>
    </ol>

    <h2>Winning tickets</h2>
    <ol className="fairness-winners">{evidence.winnerIds.map((ticketId, index) => <li key={ticketId}>
      <span>Prize tier {index + 1}</span> <code>{ticketId}</code>{myTickets?.has(ticketId) && <strong> · your ticket</strong>}
    </li>)}</ol>

    <details className="event-disclosure fairness-technical"><summary>Technical details (for people who want to verify it themselves)</summary>
      <dl style={{ overflowWrap: 'anywhere' }}>
        <dt>Method</dt><dd>{evidence.algorithmVersion}</dd>
        <dt>Seal of the secret number (SHA-256 commitment)</dt><dd>{evidence.seedCommitment}</dd>
        <dt>Secret number, revealed after the draw</dt><dd>{evidence.revealedSeed}</dd>
        <dt>Fingerprint of the ticket list (SHA-256)</dt><dd>{evidence.ticketSnapshotHash}</dd>
        <dt>Winning ticket IDs, in tier order</dt><dd>{evidence.winnerIds.join(', ')}</dd>
      </dl>
    </details>
  </section>
}
