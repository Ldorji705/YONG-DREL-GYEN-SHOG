import { LotteryDetailState } from '@/components/lottery-detail'
import { PortalLayout } from '@/components/portal-layout'
import { studentRoutes } from '@/lib/portal-nav'

export default function StudentLotteryNotFound() {
  return <PortalLayout role="student" activeSection="lotteries" eyebrow="STUDENT PORTAL" title="Lottery details" description="Check availability and reserve your tickets.">
    <main className="portal-content"><LotteryDetailState title="Event not found" message="This lottery is unavailable or has not been published." basePath={studentRoutes.lotteries}/></main>
  </PortalLayout>
}
