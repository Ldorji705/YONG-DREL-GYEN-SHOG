import Link from 'next/link'
import { CalendarDays, ClipboardCheck, LayoutDashboard, ListChecks, Menu, ShieldCheck, Trophy } from 'lucide-react'

import { portalNav } from '@/lib/portal-nav'

const icons: Record<string, typeof LayoutDashboard> = {
  dashboard: LayoutDashboard, events: CalendarDays, payments: ClipboardCheck, draws: ListChecks, winners: Trophy,
}
const links = portalNav('organizer').sidebar.map(item => ({ ...item, icon: icons[item.section] ?? LayoutDashboard }))

export function OrganizerSidebar({ activeSection }: { activeSection: string }) {
  const navigation = () => links.map(item => (
    <Link
      className={activeSection === item.section ? 'selected' : ''}
      href={item.href}
      key={item.href}
      aria-current={activeSection === item.section ? 'page' : undefined}
    >
      <item.icon size={17}/>{item.label}
    </Link>
  ))

  return <aside className="organizer-sidebar">
    <p className="portal-eyebrow">ORGANIZER SPACE</p>
    <nav className="organizer-sidebar-links" aria-label="Organizer navigation">{navigation()}</nav>
    <details className="organizer-sidebar-menu">
      <summary><Menu size={16}/> Organizer navigation</summary>
      <nav aria-label="Organizer mobile navigation">{navigation()}</nav>
    </details>
    <div className="organizer-help"><ShieldCheck/><strong>Manual review</strong><p>Payments are never automatically approved.</p></div>
  </aside>
}
