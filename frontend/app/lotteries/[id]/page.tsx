import { LotteryDetailView } from '@/components/lottery-detail'
import { PageFrame } from '@/components/platform-shell'

export default async function LotteryDetailsPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  return <PageFrame active="lotteries"><main className="portal-content"><LotteryDetailView id={id}/></main></PageFrame>
}
