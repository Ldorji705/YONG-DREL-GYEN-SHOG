import Link from 'next/link'
import { ShieldCheck } from 'lucide-react'
import { PageFrame } from './platform-shell'
import { prizeDetails } from '@/lib/api/prizes'
import { gateway, type Ticket, type Winner } from '@/lib/api/workflow'

export async function StudentRecords({ winnings = false }: { winnings?: boolean }) {
  const data = winnings
    ? await gateway<Winner[]>('/api/winners/me', {}, 'USER').catch(() => null)
    : await gateway<Ticket[]>('/api/tickets/me', {}, 'USER').catch(() => null)
  const prizes = await prizeDetails(data?.flatMap(record => 'prizeId' in record ? [record.prizeId] : []) ?? [])
  const label = winnings ? 'winning records' : 'confirmed tickets'
  return <PageFrame><main className="portal-content">
    <div className="portal-heading"><div><p className="portal-eyebrow">STUDENT PORTAL</p><h1>{winnings ? 'My winnings' : 'My tickets'}<span>.</span></h1></div></div>
    {!data?.length ? <div className="notice-card"><ShieldCheck/><div><strong role={data ? undefined : 'alert'}>
      {data ? `No ${label} yet` : `Could not load your ${label}`}
    </strong></div></div> : <div className="listing-grid">{data.map(record => <article className="portal-panel" key={record.id}>
      {'ticketNumber' in record ? <>
        <h2>{record.ticketNumber}</h2><p>{record.status}</p><p>Issued {record.issuedAt}</p>
        <Link className="text-link" href={`/student/orders/${record.orderId}`}>View order</Link>
      </> : <>
        <h2>{record.prizeTier === null ? 'Winning ticket' : `Prize tier ${record.prizeTier}`}</h2>
        <p>Ticket {record.ticketId}</p><p>Prize {prizes.get(record.prizeId)?.name ?? record.prizeId}</p>
        {prizes.get(record.prizeId)?.description && <p>{prizes.get(record.prizeId)?.description}</p>}
        <Link className="text-link" href={`/results/${record.drawId}`}>Draw fairness evidence</Link>
      </>}
      <p><Link className="text-link" href={`/lotteries/${record.eventId}`}>View lottery</Link></p>
    </article>)}</div>}
    {!winnings && <Link className="text-link" href="/student/orders">My orders</Link>}
  </main></PageFrame>
}
