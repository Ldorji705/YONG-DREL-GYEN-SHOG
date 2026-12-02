import { LotteryDetailView } from '@/components/lottery-detail'
import { PortalLayout } from '@/components/portal-layout'
import { studentRoutes } from '@/lib/portal-nav'

export default async function StudentLotteryPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  return <PortalLayout role="student" activeSection="lotteries" eyebrow="STUDENT PORTAL" title="Lottery details" description="Check availability and reserve your tickets.">
    <main className="portal-content"><LotteryDetailView id={id} basePath={studentRoutes.lotteries}/></main>
  </PortalLayout>
}
