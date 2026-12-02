'use client'

import Link from 'next/link'
import { useActionState, useState } from 'react'
import { executeDraw } from '@/app/organizer/draws/actions'
import type { OwnedPrize } from '@/lib/api/prizes'

export function DrawForm({ eventId, prizes }: { eventId: string; prizes: OwnedPrize[] }) {
  const [state, action, pending] = useActionState(executeDraw.bind(null, eventId), {})
  const available = prizes.filter(prize => prize.status === 'AVAILABLE' && prize.quantity > 0)
  const [tiers, setTiers] = useState<string[]>([available[0]?.id ?? ''])

  if (state.draw) return <Link className="text-link" href={`/organizer/draws/${state.draw.id}`}>View completed draw</Link>
  if (!available.length) return <p className="editor-help">Create at least one available prize in “Your prizes” above before running this draw.</p>

  // Each tier awards one unit of a prize, so a prize can be chosen at most `quantity` times.
  const used = new Map<string, number>()
  tiers.forEach(id => used.set(id, (used.get(id) ?? 0) + 1))
  const overused = available.find(prize => (used.get(prize.id) ?? 0) > prize.quantity)

  return <form className="auth-form" action={action}>
    <p className="editor-help">Each tier is one winner. Tier 1 is drawn first. The event needs at least as many issued tickets as tiers.</p>
    {tiers.map((selected, index) => <div className="editor-field" key={index}>
      <label htmlFor={`tier-${eventId}-${index}`}>Tier {index + 1} prize</label>
      <select id={`tier-${eventId}-${index}`} name="prize" required value={selected}
        onChange={input => setTiers(current => current.map((value, i) => i === index ? input.target.value : value))}>
        {available.map(prize => <option key={prize.id} value={prize.id}>{prize.name} (BTN {prize.value.toFixed(2)})</option>)}
      </select>
      {tiers.length > 1 && <button type="button" className="plain-link" onClick={() => setTiers(current => current.filter((_, i) => i !== index))}>Remove tier</button>}
    </div>)}
    <button type="button" className="plain-link" onClick={() => setTiers(current => [...current, available[0].id])}>Add another winner tier</button>
    {overused && <p role="alert">“{overused.name}” is chosen more times than its quantity ({overused.quantity}).</p>}
    <label><input type="checkbox" name="confirm" required/> Run the draw and publish its winning tickets.</label>
    <button className="detail-cta" disabled={pending || Boolean(overused)}>{pending ? 'Running draw…' : `Run and publish draw (${tiers.length} winner${tiers.length === 1 ? '' : 's'})`}</button>
    {state.message && <p role="alert">{state.message}</p>}
  </form>
}
