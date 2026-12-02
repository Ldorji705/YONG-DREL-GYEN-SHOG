'use client'

import { useActionState } from 'react'
import { createPrize } from '@/app/organizer/draws/actions'
import type { OwnedPrize } from '@/lib/api/prizes'

export function PrizeList({ prizes }: { prizes: OwnedPrize[] }) {
  if (!prizes.length) return <p className="editor-help">You have no prizes yet. Create one below, then choose it as a winner tier when you run a draw.</p>
  return <ul className="prize-list">{prizes.map(prize => <li key={prize.id}>
    <strong>{prize.name}</strong> · BTN {prize.value.toFixed(2)} · {prize.quantity} available · {prize.status.toLowerCase()}
    {prize.description && <><br/><small>{prize.description}</small></>}
  </li>)}</ul>
}

export function PrizeEditor() {
  const [message, action, pending] = useActionState(createPrize, '')
  return <form className="editor-form" action={action}>
    <label className="editor-field"><span>Prize name</span><input name="name" required maxLength={150} placeholder="e.g. First prize – laptop"/></label>
    <label className="editor-field"><span>Value (BTN)</span><input name="value" type="number" min="0" step="0.01" required placeholder="0.00"/></label>
    <label className="editor-field editor-field-full"><span>Description</span><textarea name="description" rows={2} maxLength={1000} placeholder="What the winner receives and how to collect it."/></label>
    <label className="editor-field"><span>Quantity</span><input name="quantity" type="number" min="1" step="1" required defaultValue={1}/><small>How many winners can receive this prize.</small></label>
    <button className="detail-cta" disabled={pending}>{pending ? 'Creating…' : 'Create prize'}</button>
    {message && <p className="editor-message" role="status">{message}</p>}
  </form>
}
