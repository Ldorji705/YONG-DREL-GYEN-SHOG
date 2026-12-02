import { PublishedLotteries } from '@/components/lottery-detail'
import { PageFrame } from '@/components/platform-shell'

export const metadata = { title: 'Explore lotteries | Yongdrel Gyenshog' }

export default function LotteriesPage() {
  return <PageFrame active="lotteries"><main className="portal-content">
    <div className="portal-heading"><div><p className="portal-eyebrow">THE CST COMMUNITY</p>
      <h1>Discover lotteries<span>.</span></h1><p>Find campus events, reserve your place, and follow the draw.</p>
    </div></div>
    <PublishedLotteries/>
  </main></PageFrame>
}
