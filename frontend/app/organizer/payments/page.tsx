import Link from 'next/link'
import { PortalLayout } from '@/components/portal-layout'
import { organizerTenants } from '@/lib/api/organizer'
import { gateway, type Order } from '@/lib/api/workflow'

const orderLabels: Record<string, string> = {
  AWAITING_PAYMENT: 'Waiting for the student to pay',
  AWAITING_VERIFICATION: 'Proof submitted · ready to review',
  CONFIRMED: 'Approved',
  FAILED: 'Closed',
}

export default async function Payments() {
  const tenants = await organizerTenants().catch(() => null)
  const groups = tenants && await Promise.all(tenants.map(async tenant => ({
    tenant, orders: await gateway<Order[]>(`/api/orders/tenant?tenantId=${tenant.tenantId}`, {}, 'ORGANIZER').catch(() => null),
  })))
  return <PortalLayout role="organizer" activeSection="payments" eyebrow="MANUAL REVIEW" title="Payment review" description="Review submitted proof and explicitly verify transferred funds.">
    <div className="organizer-page-content">
    <Link href="/organizer/dashboard" className="back-link">Organizer dashboard</Link>
    <p className="editor-help">You can approve an order once the student has uploaded proof of transfer (“ready to review”).</p>
    {!groups ? <p role="alert">Tenant information is unavailable.</p> : !groups.length ? <p>No organizer tenants found.</p> : groups.map(({ tenant, orders }) =>
      <section className="portal-panel" key={tenant.tenantId}><h2>{tenant.name}</h2>
        {!orders ? <p role="alert">Orders are unavailable.</p> : !orders.length ? <p>No orders yet.</p> : <ul>{orders.map(order =>
          <li key={order.id}><Link className="text-link" href={`/organizer/payments/${order.id}`}>{orderLabels[order.status] ?? order.status} · {order.id}</Link></li>
        )}</ul>}
      </section>)}
    </div>
  </PortalLayout>
}
