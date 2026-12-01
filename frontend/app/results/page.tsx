import Link from 'next/link'
import { Trophy } from 'lucide-react'
import { PageFrame } from '@/components/platform-shell'
import { prizeDetails } from '@/lib/api/prizes'
import { readSession } from '@/lib/auth/current-session'
import { gateway } from '@/lib/api/workflow'

type PublishedResult = { drawId: string; eventId: string; ticketId: string; prizeId: string; prizeTier: number }

export default async function Results() {
  const results = await gateway<PublishedResult[]>('/api/winners/published').catch(() => null)
  const prizes = await prizeDetails(await readSession() ? (results?.map(result => result.prizeId) ?? []) : [])
  return <PageFrame active="results"><main className="portal-content">
    <div className="portal-heading"><div><p className="portal-eyebrow">OPEN AND TRANSPARENT</p>
      <h1>Lottery results<span>.</span></h1><p>Published draw outcomes and fairness details.</p>
    </div></div>
    {!results?.length ? <section className="empty-results-page"><div className="empty-results-icon"><Trophy/></div>
      <h2>{results ? 'No published draws yet' : 'Results are temporarily unavailable'}</h2>
    </section> : <div className="listing-grid">{results.map(result => <article className="portal-panel" key={result.drawId + result.ticketId}>
      <h2>Prize tier {result.prizeTier}</h2><p>Winning ticket {result.ticketId}</p><p>Prize {prizes.get(result.prizeId)?.name ?? result.prizeId}</p>
      <p><Link className="text-link" href={`/lotteries/${result.eventId}`}>View lottery</Link></p>
      <Link className="text-link" href={`/results/${result.drawId}`}>Draw fairness evidence</Link>
    </article>)}</div>}
    <Link className="text-link" href="/student/winnings">My winnings</Link>
  </main></PageFrame>
}
