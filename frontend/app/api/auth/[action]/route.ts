import { NextRequest, NextResponse } from 'next/server'
import { z } from 'zod'
import { appOrigin, cookieOptions, dashboard, returnPathForRole, sessionCookie, verifySession } from '@/lib/auth/session'

const credentials = z.object({ email: z.email(), password: z.string().min(1) })
const studentRegistration = credentials.extend({ fullName: z.string().trim().min(1).max(150).optional() })
const application = credentials.extend({
  fullName: z.string().trim().min(1).max(150),
  organizationName: z.string().trim().min(1).max(150),
  organizationType: z.string().trim().min(1).max(80),
  contactNumber: z.string().trim().regex(/^[+0-9() -]{5,32}$/),
  terms: z.literal(true),
})
const tokenResponse = z.object({
  accessToken: z.string(),
  tokenType: z.literal('Bearer'),
  expiresIn: z.number().int().positive(),
})

function json(body: object, status = 200) {
  return NextResponse.json(body, { status, headers: { 'Cache-Control': 'no-store' } })
}

export async function POST(request: NextRequest, { params }: { params: Promise<{ action: string }> }) {
  const { action } = await params
  let origin: string
  try {
    origin = appOrigin()
  } catch {
    return json({ message: 'Authentication is unavailable.' }, 503)
  }
  if (request.headers.get('origin') !== origin) return json({ message: 'Invalid request origin.' }, 403)

  if (action === 'logout') {
    const response = NextResponse.redirect(new URL('/#home', origin), 303)
    response.headers.set('Cache-Control', 'no-store')
    response.cookies.set(sessionCookie, '', { ...cookieOptions(), maxAge: 0 })
    return response
  }
  const organizerLogin = action === 'organizer-login'
  const adminLogin = action === 'admin-login'
  const organizerRegistration = action === 'organizer-applications'
  const login = action === 'login' || organizerLogin || adminLogin
  const register = action === 'register' || organizerRegistration
  if (!login && !register) return json({ message: 'Unknown authentication action.' }, 404)

  const data = (organizerRegistration ? application : action === 'register' ? studentRegistration : credentials).safeParse(await request.json().catch(() => null))
  if (!data.success) return json({ message: 'Check the information you entered.' }, 400)
  const { password } = data.data
  if (register && (password.length < 12 || Buffer.byteLength(password) > 72)) {
    return json({ message: 'Use at least 12 characters and at most 72 UTF-8 bytes.' }, 400)
  }

  try {
    const returnTo = new URL(request.url).searchParams.get('returnTo')
    const base = process.env.API_GATEWAY_URL ?? 'http://localhost:8080'
    const upstreamAction = adminLogin ? 'login' : action
    const upstream = await fetch(new URL('/api/auth/' + upstreamAction, base), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(data.data),
      cache: 'no-store',
      redirect: 'error',
      signal: AbortSignal.timeout(8000),
    })
    if (login && upstream.status === 401) return json({ message: 'Invalid email or password.' }, 401)
    if (register && upstream.status === 409) return json({ message: 'This email address is already registered.' }, 409)
    if (organizerLogin && upstream.status === 403) {
      const result = await upstream.json()
      const message = result.status === 'PENDING' ? 'Pending review. Your organizer application is awaiting approval.'
        : result.status === 'REJECTED' ? 'Your organizer application was rejected. Contact the platform administrator for assistance.'
          : 'This account does not have organizer access. Use Student Login to continue.'
      return json({ message }, 403)
    }
    if (upstream.status === 400) return json({ message: 'Check your email address and password.' }, 400)
    if (upstream.status === 429) return json({ message: 'Too many attempts. Try again shortly.' }, 429)
    if (register && upstream.status === 201) return json({ redirectTo: organizerRegistration ? '/organizer/login?registered=1' : '/login?registered=1' }, 201)
    if (login && upstream.status === 200) {
      const result = tokenResponse.safeParse(await upstream.json())
      if (result.success) {
        const session = verifySession(result.data.accessToken)
        const ttl = session && Math.min(result.data.expiresIn, session.expiresAt - Math.ceil(Date.now() / 1000))
        if (session && ttl && ttl > 0) {
          if (organizerLogin && session.role !== 'ORGANIZER') return json({ message: 'Organizer access is required.' }, 403)
          if (adminLogin && session.role !== 'ADMIN') return json({ message: 'Administrator access is required.' }, 403)
          const redirectTo = organizerLogin
            ? returnPathForRole(returnTo, session.role)
            : adminLogin
              ? dashboard(session.role)
              : returnPathForRole(returnTo, session.role)
          const response = json({ redirectTo })
          response.cookies.set(sessionCookie, result.data.accessToken, { ...cookieOptions(), maxAge: ttl })
          return response
        }
      }
    }
  } catch {
    return json({ message: 'Authentication is temporarily unavailable. Please try again.' }, 503)
  }
  return json({ message: 'Authentication is temporarily unavailable. Please try again.' }, 502)
}
