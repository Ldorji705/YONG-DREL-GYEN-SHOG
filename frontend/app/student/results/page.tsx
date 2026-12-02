import { PortalLayout } from '@/components/portal-layout'
import { PublishedResults } from '@/components/published-results'
import { StudentLiveDraws } from '@/components/live-draws'
import { studentRoutes } from '@/lib/portal-nav'

export const metadata = { title: 'Results | Yongdrel Gyenshog' }

export default function StudentResultsPage() {
  return <PortalLayout role="student" activeSection="results" eyebrow="OPEN AND TRANSPARENT" title="Lottery results" description="Published draw outcomes and fairness details.">
    <main className="portal-content">
      <StudentLiveDraws/>
      <PublishedResults lotteriesPath={studentRoutes.lotteries} resultsPath={studentRoutes.results} winningsHref={studentRoutes.winnings}/>
    </main>
  </PortalLayout>
}
