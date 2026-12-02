import { PublishedLotteries } from '@/components/lottery-detail'
import { PortalLayout } from '@/components/portal-layout'
import { studentRoutes } from '@/lib/portal-nav'

export const metadata = { title: 'Explore lotteries | Yongdrel Gyenshog' }

export default function StudentLotteriesPage() {
  return <PortalLayout role="student" activeSection="lotteries" eyebrow="STUDENT PORTAL" title="Explore lotteries" description="Find campus events, reserve your place, and follow the draw.">
    <main className="portal-content"><PublishedLotteries basePath={studentRoutes.lotteries}/></main>
  </PortalLayout>
}
