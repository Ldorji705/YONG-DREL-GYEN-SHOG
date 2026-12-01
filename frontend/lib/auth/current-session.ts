import { cookies } from 'next/headers'
import { sessionCookie, verifySession } from './session'

export async function readSession() {
  return verifySession((await cookies()).get(sessionCookie)?.value)
}
