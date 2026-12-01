import Link from 'next/link'
import { PageFrame } from '@/components/platform-shell'
import { gateway, type Order } from '@/lib/api/workflow'

export default async function Orders() {
  const orders = await gateway<Order[]>('/api/orders/me', {}, 'USER').catch(() => null)
  return <PageFrame><main className="portal-content"><h1>My orders</h1><section className="portal-panel">
    {!orders ? <p role="alert">Orders are temporarily unavailable.</p> : orders.length ? <ul>{orders.map(order =>
      <li key={order.id}><Link href={`/student/orders/${order.id}`} className="text-link">{order.id} · {order.status}</Link></li>)}</ul> : <p>No orders yet.</p>}
  </section></main></PageFrame>
}
