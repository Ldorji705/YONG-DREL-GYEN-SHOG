import { StudentDashboard } from '@/components/portal-pages'

export const metadata = { title: 'Student dashboard | Yongdrel Gyenshog' }

export default async function StudentDashboardPage({ searchParams }: { searchParams: Promise<{ organizerAccess?: string }> }) {
  const { organizerAccess } = await searchParams
  return <StudentDashboard organizerAccessRequired={organizerAccess === 'required'} />
}
