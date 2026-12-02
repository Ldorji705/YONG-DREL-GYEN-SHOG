import { z } from 'zod'
import { verifySession } from './session'

/** Renew a session once it is in the second half of its 30-minute life. */
export const REFRESH_WINDOW_SECONDS = 15 * 60

const tokenResponse = z.object({
  accessToken: z.string(),
  tokenType: z.literal('Bearer'),
  expiresIn: z.number().int().positive(),
})

export function shouldRefresh(session: { expiresAt: number }, now = Math.floor(Date.now() / 1000)) {
  return session.expiresAt - now < REFRESH_WINDOW_SECONDS
}

/**
 * Exchanges a still-valid session token for a fresh one (sliding session). Returns null when the auth
 * service refuses or is unreachable, or when the new token is not for the same role; the caller then
 * simply keeps the current token until it expires.
 */
export async function refreshSession(token: string, role: string) {
  try {
    const response = await fetch(new URL('/api/auth/refresh', process.env.API_GATEWAY_URL ?? 'http://localhost:8080'), {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}` },
      cache: 'no-store',
      redirect: 'error',
      signal: AbortSignal.timeout(5000),
    })
    if (!response.ok) return null
    const result = tokenResponse.safeParse(await response.json())
    if (!result.success) return null
    const session = verifySession(result.data.accessToken)
    if (!session || session.role !== role) return null
    return { token: result.data.accessToken, maxAge: Math.min(result.data.expiresIn, session.expiresAt - Math.floor(Date.now() / 1000)) }
  } catch {
    return null
  }
}
