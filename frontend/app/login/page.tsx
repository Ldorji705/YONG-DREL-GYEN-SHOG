import { AuthPortal } from '@/components/auth-portal'

export const metadata = { title: 'Sign in | Yongdrel Gyenshog' }

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ registered?: string; returnTo?: string }> }) {
  const { registered, returnTo } = await searchParams
  return <AuthPortal mode="login" registered={registered === '1'} returnTo={returnTo} />
}
