import { NextRequest, NextResponse } from 'next/server'
import { dashboard, sessionCookie, verifySession } from '@/lib/auth/session'

export function proxy(request: NextRequest) {
  if (['/organizer/login', '/organizer/register'].includes(request.nextUrl.pathname)) return NextResponse.next()
  const session = verifySession(request.cookies.get(sessionCookie)?.value)
  const expectedRole = request.nextUrl.pathname.split('/')[1] === 'organizer' ? 'ORGANIZER' : 'USER'
  const response = !session || session.role !== expectedRole
    ? NextResponse.redirect(new URL(session ? dashboard(session.role) : expectedRole === 'ORGANIZER' ? '/organizer/login' : '/login', request.url))
    : NextResponse.next()
  response.headers.set('Cache-Control', 'private, no-store')
  return response
}

export const config = { matcher: ['/student/:path*', '/organizer/:path*'] }
