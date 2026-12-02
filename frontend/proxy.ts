import { NextRequest, NextResponse } from 'next/server'
import { cookieOptions, dashboard, sessionCookie, verifySession } from '@/lib/auth/session'
import { refreshSession, shouldRefresh } from '@/lib/auth/refresh'

export async function proxy(request: NextRequest) {
  if (['/organizer/login', '/organizer/register'].includes(request.nextUrl.pathname)) return NextResponse.next()
  const session = verifySession(request.cookies.get(sessionCookie)?.value)
  const isAdminPath = request.nextUrl.pathname === '/admin' || request.nextUrl.pathname.startsWith('/admin/')
  const isOrganizerPath = request.nextUrl.pathname.startsWith('/organizer/')
  if (isAdminPath && request.nextUrl.pathname === '/admin/login') {
    return session?.role === 'ADMIN'
      ? NextResponse.redirect(new URL('/admin/organizers', request.url))
      : NextResponse.next()
  }
  const expectedRole = isAdminPath ? 'ADMIN' : isOrganizerPath ? 'ORGANIZER' : 'USER'
  const loginPath = expectedRole === 'ADMIN' ? '/admin/login' : expectedRole === 'ORGANIZER' ? '/organizer/login' : '/login'
  if (!session) {
    const login = new URL(loginPath, request.url)
    login.searchParams.set('returnTo', `${request.nextUrl.pathname}${request.nextUrl.search}`)
    return NextResponse.redirect(login)
  }
  if (session.role !== expectedRole) {
    const destination = new URL(dashboard(session.role), request.url)
    if (isOrganizerPath && session.role === 'USER') {
      destination.searchParams.set('organizerAccess', 'required')
    }
    return NextResponse.redirect(destination)
  }
  // Sliding session: while the user keeps using the portal, renew the token before it expires.
  const refreshed = shouldRefresh(session)
    ? await refreshSession(request.cookies.get(sessionCookie)!.value, session.role)
    : null
  if (refreshed) {
    request.cookies.set(sessionCookie, refreshed.token)
    const headers = new Headers(request.headers)
    headers.set('cookie', request.cookies.toString())
    const response = NextResponse.next({ request: { headers } })
    response.cookies.set(sessionCookie, refreshed.token, { ...cookieOptions(), maxAge: refreshed.maxAge })
    response.headers.set('Cache-Control', 'private, no-store')
    return response
  }
  const response = NextResponse.next()
  response.headers.set('Cache-Control', 'private, no-store')
  return response
}

export const config = { matcher: ['/student/:path*', '/organizer/:path*', '/admin', '/admin/:path*'] }
