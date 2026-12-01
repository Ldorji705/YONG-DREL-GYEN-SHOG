import { gateway } from './workflow'

export type Tenant = { tenantId: string; name: string; status: string }

export function organizerTenants() {
  return gateway<Tenant[]>('/api/tenants/me', {}, 'ORGANIZER')
}

export type OwnedEvent = {
  id: string; tenantId: string; title: string; description: string | null
  startDate: string; endDate: string; status: string; maxTickets: number
  ticketPrice: number | null; currency: string | null
}

export async function organizerEvents() {
  const tenants = await organizerTenants()
  return Promise.all(tenants.map(async tenant => ({
    tenant,
    events: await gateway<OwnedEvent[]>(`/api/events?tenantId=${tenant.tenantId}`, {}, 'ORGANIZER'),
  })))
}
