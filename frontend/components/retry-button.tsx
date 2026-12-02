'use client'

import { useRouter } from 'next/navigation'

export function RetryButton() {
  const router = useRouter()
  return <button className="portal-retry" type="button" onClick={() => router.refresh()}>Retry</button>
}
