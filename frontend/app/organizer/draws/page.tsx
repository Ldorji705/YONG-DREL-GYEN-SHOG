import Link from 'next/link'
import { PortalLayout } from '@/components/portal-layout'
import { DrawForm } from '@/components/draw-form'
import { DrawReveal } from '@/components/draw-reveal'
import { isLive, loadReveal } from '@/components/live-draws'
import { DrawScheduleForm } from '@/components/draw-schedule-form'
import { PrizeEditor, PrizeList } from '@/components/prize-editor'
import { organizerPrizes } from '@/lib/api/prizes'
import { RetryButton } from '@/components/retry-button'
import { organizerEvents } from '@/lib/api/organizer'
import { gateway, type DrawSchedule } from '@/lib/api/workflow'

function localTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Time unavailable' : new Intl.DateTimeFormat('en-BT', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Thimphu',
  }).format(date)
}

export default async function Draws() {
  const [groups, draws, prizes] = await Promise.all([
    organizerEvents().catch(() => null),
    gateway<DrawSchedule[]>('/api/draws/organizer/me', {}, 'ORGANIZER').catch(() => null),
    organizerPrizes().catch(() => null),
  ])
  const reveals = new Map(await Promise.all((draws ?? []).filter(draw => isLive(draw)).map(async draw =>
    [draw.drawId, await loadReveal(draw.drawId).catch(() => null)] as const)))
  const prizeNames = new Map(prizes?.map(prize => [prize.id, prize.name]) ?? [])
  const events = groups?.flatMap(group => group.events)
    .filter(event => event.status === 'COMPLETED' && Date.parse(event.endDate + 'Z') <= Date.now())
  return <PortalLayout role="organizer" activeSection="draws" eyebrow="FAIR AND TRANSPARENT" title="Draw management" description="Review completed events and publish verified outcomes.">
    <div className="organizer-page-content">
    <Link href="/organizer/dashboard" className="back-link">Organizer overview</Link>
    <section className="portal-panel"><h2>Your prizes</h2>
      {prizes === null ? <p role="alert">Prizes are temporarily unavailable. <RetryButton/></p> : <PrizeList prizes={prizes}/>}
      <details className="event-disclosure"><summary>Create a prize</summary><PrizeEditor/></details>
    </section>
    {!events ? <p role="alert">Events are temporarily unavailable. <RetryButton/></p>
      : draws === null ? <p role="alert">Draw records are temporarily unavailable. Scheduling is disabled until records can be checked. <RetryButton/></p>
        : !events.length ? <p>No completed events are ready for draw review.</p>
          : events.map(event => {
            const draw = draws.find(record => record.eventId === event.id)
            const scheduledAt = draw?.scheduledAt ? Date.parse(draw.scheduledAt) : Number.NaN
            return <section className="portal-panel" key={event.id}>
              <h2>{event.title}</h2>
              {!draw
                ? <><DrawScheduleForm eventId={event.id}/><p className="widget-note">Schedule a draw before publishing its result.</p></>
                : <>
                    <p>Draw status: <strong>{draw.status}</strong></p>
                    {draw.scheduledAt && <p>Scheduled for <time>{localTime(draw.scheduledAt)}</time></p>}
                    {draw.completedAt && <p>Completed <time>{localTime(draw.completedAt)}</time></p>}
                    {draw.status === 'SCHEDULED' && Number.isFinite(scheduledAt) && scheduledAt <= Date.now()
                      ? <DrawForm eventId={event.id} prizes={prizes ?? []}/>
                      : draw.status === 'SCHEDULED'
                        ? <p className="widget-note">The draw can be run at its scheduled time.</p>
                        : draw.status === 'COMPLETED'
                          ? <>
                              {(() => {
                                const reveal = reveals.get(draw.drawId)
                                return reveal?.revealAt && <DrawReveal title={event.title} revealAt={reveal.revealAt} revealed={reveal.revealed}
                                  winners={reveal.winners.map(winner => ({ ...winner, prizeName: prizeNames.get(winner.prizeId) ?? 'Prize' }))}/>
                              })()}
                              <Link className="text-link" href={`/organizer/draws/${draw.drawId}`}>View completed draw</Link>
                            </>
                          : <p className="widget-note">This draw is not ready to run.</p>}
                  </>}
            </section>
          })}
    </div>
  </PortalLayout>
}
