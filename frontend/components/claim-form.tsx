'use client'

import { useActionState } from 'react'
import { submitPrizeClaim } from '@/app/student/winnings/actions'

export function ClaimForm({ winnerId, prizeId }: { winnerId: string; prizeId: string }) {
  const [message, action, pending] = useActionState(
    submitPrizeClaim.bind(null, winnerId, prizeId),
    '',
  )

  return <form action={action}>
    <button className="detail-cta" disabled={pending}>
      {pending ? 'Submitting claim…' : 'Claim prize'}
    </button>
    {message && <p className="auth-notice" role="status">{message}</p>}
  </form>
}
