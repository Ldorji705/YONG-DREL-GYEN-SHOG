import { createPublicKey, verify } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

export const sessionCookie = 'yongdrel_session'
export type Role = 'USER' | 'ORGANIZER'

export function dashboard(role: Role) {
  return role === 'ORGANIZER' ? '/organizer/dashboard' : '/student/dashboard'
}

export function cookieOptions() {
  return {
    httpOnly: true,
    sameSite: 'lax' as const,
    secure: new URL(appOrigin()).protocol === 'https:',
    path: '/',
  }
}

export function appOrigin() {
  const url = new URL(process.env.APP_ORIGIN ?? 'http://localhost:3000')
  if (url.protocol !== 'https:' &&
      (url.protocol !== 'http:' || !['localhost', '127.0.0.1', '[::1]'].includes(url.hostname))) {
    throw new Error('APP_ORIGIN must use HTTPS outside localhost')
  }
  return url.origin
}

let verificationKey: ReturnType<typeof createPublicKey> | undefined

export function verifySession(token?: string): { role: Role; expiresAt: number } | null {
  if (!token || !/^[\w-]+\.[\w-]+\.[\w-]+$/.test(token)) return null
  try {
    const [header, payload, signature] = token.split('.')
    if (JSON.parse(Buffer.from(header, 'base64url').toString()).alg !== 'RS256') return null
    verificationKey ??= createPublicKey(
      process.env.AUTH_JWT_PUBLIC_KEY || readFileSync(
        resolve(process.env.AUTH_JWT_PUBLIC_KEY_PATH ?? '../infrastructure/keys/public.pem'),
      ),
    )
    if (verificationKey.asymmetricKeyType !== 'rsa' ||
        !verify('RSA-SHA256', Buffer.from(header + '.' + payload), verificationKey, Buffer.from(signature, 'base64url'))) {
      return null
    }
    const { iss, aud, exp, nbf, sub, role } = JSON.parse(Buffer.from(payload, 'base64url').toString())
    const audience = process.env.AUTH_JWT_AUDIENCE ?? 'yongdrel-api'
    const now = Math.floor(Date.now() / 1000)
    if (iss !== (process.env.AUTH_JWT_ISSUER ?? 'yongdrel-auth') ||
        !(aud === audience || (Array.isArray(aud) && aud.includes(audience))) ||
        !Number.isSafeInteger(exp) || exp <= now ||
        (nbf !== undefined && (!Number.isSafeInteger(nbf) || nbf > now)) ||
        typeof sub !== 'string' || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(sub) ||
        (role !== 'USER' && role !== 'ORGANIZER')) return null
    return { role, expiresAt: exp }
  } catch {
    return null
  }
}
