import { notFound } from 'next/navigation'
import Link from 'next/link'
import { z } from 'zod'
import { PageFrame } from '@/components/platform-shell'
import { DrawEvidence } from '@/components/published-results'

export default async function EvidencePage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  return <PageFrame active="results"><main className="portal-content"><Link className="back-link" href="/results">Published results</Link>
    <DrawEvidence id={id}/>
  </main></PageFrame>
}
