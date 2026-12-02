import Link from 'next/link'
import { Menu } from 'lucide-react'
import { Brand } from '@/components/brand'
import { LogoutForm } from '@/components/logout-form'
import { campusImage } from '@/lib/events'
import { OrganizerSidebar } from '@/components/organizer-sidebar'
import { portalNav } from '@/lib/portal-nav'

export function PortalLayout({
  role,
  eyebrow,
  title,
  description,
  activeSection = 'dashboard',
  children,
}: {
  role: 'student' | 'organizer'
  eyebrow: string
  title: string
  description: string
  activeSection?: string
  children: React.ReactNode
}) {
  const { home, links } = portalNav(role)
  return <div className={`portal-page portal-page-${role}`}>
    <header
      className="portal-masthead"
      style={{ backgroundImage: `linear-gradient(90deg, rgba(8,24,39,.88), rgba(8,24,39,.66)), url('${campusImage}')` }}
    >
      <div className="site-header portal-site-header">
        <div className="nav-wrap portal-nav-wrap">
          <Brand href={home}/>
          {links.length > 0 && <>
            <nav className="portal-nav-links" aria-label="Student navigation">
              {links.map(link => <Link href={link.href} key={link.href}>{link.label}</Link>)}
            </nav>
            <div className="portal-header-actions"><LogoutForm/></div>
            <details className="portal-mobile-menu">
              <summary aria-label="Open student navigation"><Menu size={21}/></summary>
              <nav aria-label="Student mobile navigation">
                {links.map(link => <Link href={link.href} key={link.href}>{link.label}</Link>)}
                <LogoutForm/>
              </nav>
            </details>
          </>}
          {!links.length && <div className="portal-header-actions"><LogoutForm/></div>}
        </div>
      </div>
      <div className="portal-title">
        <p className="eyebrow"><span className="eyebrow-line"/>{eyebrow}</p>
        <h1 data-cy="page-title">{title}<span>.</span></h1>
        <p>{description}</p>
      </div>
    </header>
    {role === 'organizer'
      ? <main className="portal-content organizer-layout">
          <OrganizerSidebar activeSection={activeSection}/>
          <section className="organizer-main">{children}</section>
        </main>
      : children}
  </div>
}
