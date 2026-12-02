import { PortalLayout } from '@/components/portal-layout'
import { StudentOrdersError, StudentOrdersList, type StudentOrderCard } from '@/components/student-orders-list'
import { gateway, WorkflowError, type Order, type Payment, type PublishedEvent } from '@/lib/api/workflow'

export const metadata = { title: 'My orders | Yongdrel Gyenshog' }

export default async function Orders() {
  const orders = await gateway<Order[]>('/api/orders/me', {}, 'USER').catch(() => null)

  let orderCards: StudentOrderCard[] = []
  if (orders) {
    const [events, paymentResults] = await Promise.all([
      gateway<PublishedEvent[]>('/api/events/published').catch(() => []),
      Promise.all(orders.map(async order => {
        try {
          return await gateway<Payment[]>(`/api/payments/order/${order.id}/history`, {}, 'USER')
        } catch (error) {
          if (error instanceof WorkflowError && error.status === 404) return []
          return undefined
        }
      })),
    ])
    const eventTitles = new Map(events.map(event => [event.id, event.title]))
    orderCards = orders.map((order, index) => ({
      order,
      eventTitle: order.eventTitle ?? eventTitles.get(order.eventId) ?? null,
      payments: paymentResults[index] ?? [],
      paymentUnavailable: paymentResults[index] === undefined,
    }))
  }

  return <PortalLayout role="student" eyebrow="STUDENT PORTAL" title="My orders" description="Review your lottery orders and payment status.">
    <main className="portal-content">
      {!orders
        ? <StudentOrdersError/>
        : <StudentOrdersList orders={orderCards}/>}
    </main>
  </PortalLayout>
}
