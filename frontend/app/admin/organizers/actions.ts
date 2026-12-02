'use server'

import { cookies } from 'next/headers'
import { redirect } from 'next/navigation'
import { z } from 'zod'
import { cookieOptions, sessionCookie, verifySession } from '@/lib/auth/session'

const statusSchema = z.enum(['PENDING', 'APPROVED', 'REJECTED'])
const requestSchema = z.object({
  id: z.uuid(),
  email: z.email(),
  fullName: z.string(),
  organizationName: z.string(),
  organizationType: z.string(),
  contactNumber: z.string(),
  organizationDescription: z.string(),
  status: statusSchema,
  requestedAt: z.string(),
  reviewedAt: z.string().nullable(),
  rejectionReason: z.string().nullable(),
})
const pageSchema = z.object({
  items: z.array(requestSchema),
  page: z.number().int().nonnegative(),
  size: z.number().int().positive(),
  totalElements: z.number().int().nonnegative(),
  totalPages: z.number().int().nonnegative(),
  hasNext: z.boolean(),
})

export type AdminOrganizerRequest = z.infer<typeof requestSchema>
export type OrganizerRequestPage = z.infer<typeof pageSchema>
export type AdminActionResult<T> = { data: T } | { error: string }

async function adminRequest(path: string, init?: RequestInit): Promise<Response | AdminActionResult<never>> {
  const cookieStore = await cookies()
  const token = cookieStore.get(sessionCookie)?.value
  const session = verifySession(token)
  if (!token || session?.role !== 'ADMIN') return { error: 'Administrator session expired. Sign in again.' }

  try {
    const gateway = new URL(process.env.API_GATEWAY_URL ?? 'http://localhost:8080')
    if (!['http:', 'https:'].includes(gateway.protocol) || gateway.username || gateway.password) {
      return { error: 'API Gateway configuration is invalid.' }
    }
    return await fetch(new URL(path, gateway), {
      ...init,
      headers: {
        Accept: 'application/json',
        Authorization: `Bearer ${token}`,
        ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
        ...init?.headers,
      },
      cache: 'no-store',
      redirect: 'error',
      signal: AbortSignal.timeout(8000),
    })
  } catch {
    return { error: 'Auth Service is unavailable. Try again when it is running.' }
  }
}

function isError(value: Response | AdminActionResult<never>): value is AdminActionResult<never> {
  return !(value instanceof Response)
}

export async function listOrganizerRequests(
  status: string,
  page: number,
  email: string,
): Promise<AdminActionResult<OrganizerRequestPage>> {
  const parsedStatus = statusSchema.safeParse(status)
  const parsedQuery = z.object({
    page: z.number().int().nonnegative().max(100000),
    email: z.string().trim().max(254),
  }).safeParse({ page, email })
  if (!parsedStatus.success || !parsedQuery.success) return { error: 'Invalid request filter.' }
  const params = new URLSearchParams({
    status: parsedStatus.data,
    page: String(parsedQuery.data.page),
    size: '20',
  })
  if (parsedQuery.data.email) params.set('email', parsedQuery.data.email)

  const response = await adminRequest(`/api/admin/organizer-requests?${params}`)
  if (isError(response)) return response
  if (!response.ok) return { error: `Could not load requests (HTTP ${response.status}).` }
  const data = pageSchema.safeParse(await response.json().catch(() => null))
  return data.success ? { data: data.data } : { error: 'Auth Service returned invalid request data.' }
}

async function decision(
  id: string,
  action: 'approve' | 'reject',
  reason?: string,
): Promise<AdminActionResult<AdminOrganizerRequest>> {
  const parsed = z.object({
    id: z.uuid(),
    reason: z.string().trim().max(500).optional(),
  }).safeParse({ id, reason })
  if (!parsed.success) return { error: 'Invalid organizer request.' }

  const response = await adminRequest(
    `/api/admin/organizer-requests/${parsed.data.id}/${action}`,
    {
      method: 'POST',
      ...(action === 'reject' ? { body: JSON.stringify({ reason: parsed.data.reason ?? null }) } : {}),
    },
  )
  if (isError(response)) return response
  if (response.status === 401) {
    const cookieStore = await cookies()
    cookieStore.set(sessionCookie, '', { ...cookieOptions(), maxAge: 0 })
    return { error: 'Administrator session expired. Sign in again.' }
  }
  if (response.status === 409) return { error: 'This request has already been reviewed. Refresh the list.' }
  if (!response.ok) return { error: `Decision was not accepted (HTTP ${response.status}).` }
  const data = requestSchema.safeParse(await response.json().catch(() => null))
  return data.success ? { data: data.data } : { error: 'Auth Service returned invalid decision data.' }
}

export async function approveOrganizerRequest(id: string) {
  return decision(id, 'approve')
}

export async function rejectOrganizerRequest(id: string, reason: string) {
  return decision(id, 'reject', reason)
}

export async function signOutAdmin() {
  const cookieStore = await cookies()
  cookieStore.set(sessionCookie, '', { ...cookieOptions(), maxAge: 0 })
  redirect('/admin/login')
}
