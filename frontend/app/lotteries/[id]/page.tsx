import { notFound } from 'next/navigation'
import { z } from 'zod'
import { LotteryDetail, LotteryDetailState } from '@/components/lottery-detail'
import { eventAvailability, publishedEvent } from '@/lib/api/events'
import { WorkflowError } from '@/lib/api/workflow'
import { readSession } from '@/lib/auth/current-session'

export default async function LotteryDetailsPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  const event = await publishedEvent(id).catch((error: unknown) => error instanceof Error ? error : new Error())
  if (event instanceof WorkflowError && event.status === 404) notFound()
  if (event instanceof Error) return <LotteryDetailState title="Event temporarily unavailable" message="We couldn’t load this lottery. Try again shortly." />
  const student = (await readSession())?.role === 'USER'
  const inventory = student ? await eventAvailability(id).catch(() => undefined) : undefined
  return <LotteryDetail event={event} inventory={inventory} student={student} />
}
