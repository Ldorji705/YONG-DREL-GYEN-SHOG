import { cookies } from 'next/headers'
import { sessionCookie, verifySession, type Role } from '@/lib/auth/session'

export class WorkflowError extends Error {
  constructor(public status: number) { super('The request failed.') }
}

export async function gatewayRequest(path: string, options: RequestInit = {}, role?: Role) {
  const token = (await cookies()).get(sessionCookie)?.value
  const session = verifySession(token)
  if (role && session?.role !== role) throw new WorkflowError(session ? 403 : 401)
  const headers = new Headers(options.headers)
  if (token && session) headers.set('Authorization', `Bearer ${token}`)
  try {
    const response = await fetch(new URL(path, process.env.API_GATEWAY_URL ?? 'http://localhost:8080'), {
      ...options, headers, cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(10000),
    })
    if (!response.ok) throw new WorkflowError(response.status)
    return response
  } catch (error) {
    throw error instanceof WorkflowError ? error : new WorkflowError(503)
  }
}

export async function gateway<T>(path: string, options?: RequestInit, role?: Role): Promise<T> {
  const response = await gatewayRequest(path, options, role)
  return response.json()
}

export function jsonRequest(body: object, method = 'POST'): RequestInit {
  return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }
}

export type Order = { id: string; eventId: string; reservationId: string; status: string; createdAt: string }
export type Payment = {
  id: string; orderId: string; status: string; amount: number; currency: string; paymentProofId: string | null
}
export type Ticket = { id: string; ticketNumber: string; eventId: string; orderId: string; status: string; issuedAt: string }
export type Winner = { id: string; drawId: string; eventId: string; ticketId: string; prizeId: string; prizeTier: number | null }
export type Draw = {
  id: string; eventId: string; status: string; eligibleTicketCount: number
  winners: { ticketId: string; prizeId: string; selectionOrder: number }[]
}
export type Evidence = { seedCommitment: string; revealedSeed: string; ticketSnapshotHash: string; algorithmVersion: string; winnerIds: string[] }
