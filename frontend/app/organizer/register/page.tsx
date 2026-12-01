import { AuthPortal } from '@/components/auth-portal'

export default async function OrganizerAuthPage({ searchParams }: { searchParams: Promise<{ registered?: string }> }) {
  const { registered } = await searchParams
  return <AuthPortal mode="register" organizer registered={registered === '1'} />
}
