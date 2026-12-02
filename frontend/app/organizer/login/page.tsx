import { AuthPortal } from '@/components/auth-portal'

export default async function OrganizerAuthPage({ searchParams }: { searchParams: Promise<{ registered?: string; returnTo?: string }> }) {
  const { registered, returnTo } = await searchParams
  return <AuthPortal mode="login" organizer registered={registered === '1'} returnTo={returnTo} />
}
