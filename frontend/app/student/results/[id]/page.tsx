import Link from 'next/link'
import { notFound } from 'next/navigation'
import { z } from 'zod'
import { PortalLayout } from '@/components/portal-layout'
import { DrawEvidence } from '@/components/published-results'
import { studentRoutes } from '@/lib/portal-nav'

export default async function StudentEvidencePage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) notFound()
  return <PortalLayout role="student" activeSection="results" eyebrow="OPEN AND TRANSPARENT" title="Draw fairness evidence" description="How this draw was selected and verified.">
    <main className="portal-content"><Link className="back-link" href={studentRoutes.results}>Published results</Link>
      <DrawEvidence id={id}/>
    </main>
  </PortalLayout>
}
