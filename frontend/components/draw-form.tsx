'use client'

import Link from 'next/link'
import { useActionState } from 'react'
import { executeDraw } from '@/app/organizer/draws/actions'

export function DrawForm({ eventId }: { eventId: string }) {
  const [state, action, pending] = useActionState(executeDraw.bind(null, eventId), {})
  if (state.draw) return <Link className="text-link" href={`/organizer/draws/${state.draw.id}`}>View completed draw</Link>
  return <form className="auth-form" action={action}>
    <label>Prize IDs in tier order<textarea name="prizes" rows={2} required/></label>
    <label><input type="checkbox" name="confirm" required/> Run the draw and publish its winning tickets.</label>
    <button className="detail-cta" disabled={pending}>{pending ? 'Running draw…' : 'Run and publish draw'}</button>
    {state.message && <p role="alert">{state.message}</p>}
  </form>
}
