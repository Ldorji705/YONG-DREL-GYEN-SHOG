import Link from 'next/link'
import { PageFrame } from '@/components/platform-shell'
import { organizerTenants } from '@/lib/api/organizer'
import { gateway, type Order } from '@/lib/api/workflow'

export default async function Payments() {
  const tenants = await organizerTenants().catch(() => null)
  const groups = tenants && await Promise.all(tenants.map(async tenant => ({
    tenant, orders: await gateway<Order[]>(`/api/orders/tenant?tenantId=${tenant.tenantId}`, {}, 'ORGANIZER').catch(() => null),
  })))
  return <PageFrame><main className="portal-content"><div className="portal-heading"><h1>Payment review</h1></div>
    <Link href="/organizer/dashboard" className="back-link">Organizer dashboard</Link>
    {!groups ? <p role="alert">Tenant information is unavailable.</p> : !groups.length ? <p>No organizer tenants found.</p> : groups.map(({ tenant, orders }) =>
      <section className="portal-panel" key={tenant.tenantId}><h2>{tenant.name}</h2>
        {!orders ? <p role="alert">Orders are unavailable.</p> : !orders.length ? <p>No orders yet.</p> : <ul>{orders.map(order =>
          <li key={order.id}><Link className="text-link" href={`/organizer/payments/${order.id}`}>{order.status} · {order.id}</Link></li>
        )}</ul>}
      </section>)}
  </main></PageFrame>
}
