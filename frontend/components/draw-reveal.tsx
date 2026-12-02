'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { Trophy } from 'lucide-react'
import { ticketBoxes } from '@/lib/ticket-boxes'

export const REVEAL_DELAY_MS = 5 * 60 * 1000

export type RevealWinner = {
  prizeTier: number
  ticketId: string
  ticketNumber: string | null
  prizeName: string
  mine?: boolean
}

const DIGIT_SETTLE_MS = 450
const ROW_LEAD_MS = 900


function clock(ms: number) {
  const seconds = Math.ceil(ms / 1000)
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
}

/**
 * Countdown until the draw's public reveal time, then the winning ticket numbers roll into place.
 * The server only returns winners once the reveal time has passed, so nothing is hidden client-side.
 */
export function DrawReveal({ title, revealAt, revealed, winners }: {
  title: string
  revealAt: string
  revealed: boolean
  winners: RevealWinner[]
}) {
  const router = useRouter()
  const target = Date.parse(revealAt)
  const [now, setNow] = useState<number | null>(null)

  useEffect(() => {
    if (revealed) return
    const tick = () => setNow(Date.now())
    tick()
    const timer = setInterval(tick, 250)
    return () => clearInterval(timer)
  }, [revealed])

  // Waiting on the countdown counts as using the site: refresh once a minute so the session is renewed
  // (the proxy extends it) instead of expiring and sending the viewer to the login page at zero.
  useEffect(() => {
    if (revealed) return
    const keepAlive = setInterval(() => router.refresh(), 60_000)
    return () => clearInterval(keepAlive)
  }, [revealed, router])

  const remaining = now === null ? null : Math.max(0, target - now)
  const finished = remaining === 0

  // At zero, ask the server for the result; keep asking briefly in case clocks differ by a few seconds.
  useEffect(() => {
    if (revealed || !finished) return
    router.refresh()
    const retry = setInterval(() => router.refresh(), 3000)
    return () => clearInterval(retry)
  }, [revealed, finished, router])

  if (!revealed) {
    const elapsed = remaining === null ? 0 : Math.min(1, 1 - remaining / REVEAL_DELAY_MS)
    return <section className="draw-reveal" aria-live="polite">
      <div className="reveal-countdown">
        <small>{title.toUpperCase()}</small>
        <p className="reveal-lead">{finished ? 'Revealing the winning tickets…' : 'Winning tickets are revealed in'}</p>
        <div className="reveal-clock" role="timer">{remaining === null ? '--:--' : clock(remaining)}</div>
        <div className="reveal-progress" aria-hidden="true"><i style={{ width: `${elapsed * 100}%` }}/></div>
        <p className="reveal-note">The draw is already sealed. Everyone sees the result at the same moment.</p>
      </div>
    </section>
  }

  let delay = 0
  const rows = [...winners].sort((a, b) => a.prizeTier - b.prizeTier).map(winner => {
    const boxes = ticketBoxes(winner.ticketNumber)
    const start = delay
    delay += ROW_LEAD_MS + (boxes ? (boxes.length - 2) * DIGIT_SETTLE_MS : 0) + 400
    return { winner, boxes, start }
  })

  return <section className="draw-reveal">
    <header className="reveal-heading"><Trophy aria-hidden="true"/><div><small>WINNING TICKETS</small><h2>{title}</h2></div></header>
    {!rows.length ? <p className="editor-help">No winners were recorded for this draw.</p> : rows.map(({ winner, boxes, start }) =>
      <article className="reveal-row" key={winner.ticketId}>
        <header>
          <span><strong>Tier {winner.prizeTier}</strong> · {winner.prizeName}</span>
          {winner.mine && <RevealLater delay={start + ROW_LEAD_MS + (boxes ? (boxes.length - 2) * DIGIT_SETTLE_MS : 0)}>
            <span className="reveal-mine">Your ticket!</span>
          </RevealLater>}
        </header>
        {boxes
          ? <TicketBoxes chars={boxes} startDelay={start}/>
          : <p className="editor-help">Ticket ref {winner.ticketId.slice(0, 8).toUpperCase()}</p>}
      </article>)}
  </section>
}

function useElapsed(active: boolean) {
  const [elapsed, setElapsed] = useState(0)
  useEffect(() => {
    if (!active) return
    const started = performance.now()
    let frame = requestAnimationFrame(function step(time) {
      setElapsed(time - started)
      frame = requestAnimationFrame(step)
    })
    return () => cancelAnimationFrame(frame)
  }, [active])
  return elapsed
}

function useReducedMotion() {
  const [reduced, setReduced] = useState(false)
  useEffect(() => setReduced(window.matchMedia('(prefers-reduced-motion: reduce)').matches), [])
  return reduced
}

function RevealLater({ delay, children }: { delay: number; children: React.ReactNode }) {
  const reduced = useReducedMotion()
  const [shown, setShown] = useState(false)
  useEffect(() => {
    const timer = setTimeout(() => setShown(true), reduced ? 0 : delay)
    return () => clearTimeout(timer)
  }, [delay, reduced])
  return shown ? children : null
}

/** One tall box per character. "Y" and "G" are fixed; each digit rolls and settles left to right. */
export function TicketBoxes({ chars, startDelay = 0 }: { chars: string[]; startDelay?: number }) {
  const reduced = useReducedMotion()
  const lastSettle = startDelay + ROW_LEAD_MS + (chars.length - 2) * DIGIT_SETTLE_MS
  const [done, setDone] = useState(false)
  const elapsed = useElapsed(!reduced && !done)

  useEffect(() => {
    if (!reduced && elapsed > lastSettle + 100) setDone(true)
  }, [elapsed, lastSettle, reduced])

  return <div className="ticket-boxes" role="img" aria-label={`Ticket ${chars.slice(0, 2).join('')}-${chars.slice(2).join('')}`}>
    {chars.map((char, index) => {
      const prefix = index < 2
      const settleAt = startDelay + ROW_LEAD_MS + (index - 1) * DIGIT_SETTLE_MS
      const settled = prefix || reduced || done || elapsed >= settleAt
      const rolling = !settled && elapsed >= startDelay
      const shown = settled ? char : rolling ? String(Math.floor(elapsed / 70 + index * 3) % 10) : '·'
      return <span key={index} aria-hidden="true"
        className={`ticket-box${prefix ? ' is-prefix' : ''}${rolling ? ' is-rolling' : ''}${settled && !prefix && !reduced && !done ? ' is-settled' : ''}`}>
        {shown}
      </span>
    })}
  </div>
}
