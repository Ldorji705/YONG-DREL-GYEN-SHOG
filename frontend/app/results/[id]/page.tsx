import { notFound } from 'next/navigation'
import Link from 'next/link'
import { z } from 'zod'
import { PageFrame } from '@/components/platform-shell'
import { readSession } from '@/lib/auth/current-session'
import { gateway, type Evidence } from '@/lib/api/workflow'

export default async function EvidencePage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const session = await readSession()
  const evidence = session && await gateway<Evidence>(`/api/draws/${id}/verification-evidence`).catch(() => null)
  return <PageFrame active="results"><main className="portal-content"><Link className="back-link" href="/results">Published results</Link>
    <section className="portal-panel"><h1>Draw fairness evidence</h1>
    {!session ? <Link className="text-link" href="/login">Sign in to view fairness evidence</Link>
      : !evidence ? <p role="alert">Fairness evidence is unavailable for this draw.</p> : <dl style={{ overflowWrap: 'anywhere' }}>
        <dt>Algorithm</dt><dd>{evidence.algorithmVersion}</dd>
        <dt>Seed commitment</dt><dd>{evidence.seedCommitment}</dd>
        <dt>Revealed seed</dt><dd>{evidence.revealedSeed}</dd>
        <dt>Ticket snapshot hash</dt><dd>{evidence.ticketSnapshotHash}</dd>
        <dt>Winning ticket IDs</dt><dd>{evidence.winnerIds.join(', ')}</dd>
      </dl>}
    </section></main></PageFrame>
}
