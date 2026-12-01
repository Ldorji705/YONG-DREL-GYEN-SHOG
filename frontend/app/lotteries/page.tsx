import { LotteryBrowser } from "@/components/lottery-browser"
import { PageFrame } from '@/components/platform-shell'
import { publishedEvents } from '@/lib/api/events'

export const metadata = { title: 'Explore lotteries | Yongdrel Gyenshog' }

export default async function LotteriesPage() {
  const events = await publishedEvents().catch(() => null)
  return <PageFrame active="lotteries"><main className="portal-content">
    <div className="portal-heading"><div><p className="portal-eyebrow">THE CST COMMUNITY</p>
      <h1>Discover lotteries<span>.</span></h1><p>Find campus events, reserve your place, and follow the draw.</p>
    </div></div>
    {events ? <LotteryBrowser events={events}/> : <section className="listing-empty"><h2>Lottery listings unavailable</h2><p>Try again shortly.</p></section>}
  </main></PageFrame>
}
