'use client'

import { useRouter } from 'next/navigation'
import { useEffect, useTransition } from 'react'

export function AvailabilityRefresh() {
  const router = useRouter()
  const [pending, startTransition] = useTransition()
  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') router.refresh()
    }, 20000)
    return () => window.clearInterval(timer)
  }, [router])
  return <button type="button" className="plain-link" disabled={pending} onClick={() => startTransition(() => router.refresh())}>
    {pending ? 'Refreshing…' : 'Refresh availability'}
  </button>
}
