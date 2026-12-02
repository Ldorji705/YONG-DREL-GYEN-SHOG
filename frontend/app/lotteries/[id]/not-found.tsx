import { LotteryDetailState } from '@/components/lottery-detail'
import { PageFrame } from '@/components/platform-shell'

export default function EventNotFound() {
  return <PageFrame active="lotteries"><main className="portal-content">
    <LotteryDetailState title="Event not found" message="This lottery is unavailable or has not been published." />
  </main></PageFrame>
}
