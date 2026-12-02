import { LotteryDetailState } from '@/components/lottery-detail'
import { PageFrame } from '@/components/platform-shell'

export default function Loading() {
  return <PageFrame active="lotteries"><main className="portal-content">
    <LotteryDetailState title="Loading event" message="Fetching event details and ticket availability." />
  </main></PageFrame>
}
