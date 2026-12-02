import { HowItWorksSection } from '@/components/how-it-works'
import { PortalLayout } from '@/components/portal-layout'
import { studentRoutes } from '@/lib/portal-nav'

export const metadata = { title: 'How it works | Yongdrel Gyenshog' }

export default function StudentHowItWorksPage() {
  return <PortalLayout role="student" activeSection="how-it-works" eyebrow="STUDENT PORTAL" title="How it works" description="From first click to final draw.">
    <HowItWorksSection exploreHref={studentRoutes.lotteries}/>
  </PortalLayout>
}
