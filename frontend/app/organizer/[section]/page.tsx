import { OrganizerPortal } from '@/components/portal-pages'

export default async function OrganizerPage({ params }: { params: Promise<{ section: string }> }) {
  const { section } = await params
  return <OrganizerPortal section={section} />
}
