import { AuthPortal } from '@/components/auth-portal'

export const metadata = { title: 'Sign in | Yongdrel Gyenshog' }

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ registered?: string }> }) {
  const { registered } = await searchParams
  return <AuthPortal mode="login" registered={registered === '1'} />
}
