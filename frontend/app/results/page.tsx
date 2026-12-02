import { PageFrame } from '@/components/platform-shell'
import { PublishedResults } from '@/components/published-results'

export default function Results() {
  return <PageFrame active="results"><main className="portal-content">
    <div className="portal-heading"><div><p className="portal-eyebrow">OPEN AND TRANSPARENT</p>
      <h1>Lottery results<span>.</span></h1><p>Published draw outcomes and fairness details.</p>
    </div></div>
    <PublishedResults/>
  </main></PageFrame>
}
