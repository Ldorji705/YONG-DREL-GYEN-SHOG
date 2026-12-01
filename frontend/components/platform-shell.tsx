import Link from 'next/link'
import { LogoutForm } from '@/components/logout-form'
import { readSession } from '@/lib/auth/current-session'
import { ArrowRight, Menu, Ticket } from 'lucide-react'

export function Brand({ light = false }: { light?: boolean }) {
  return <Link href="/" className={`platform-brand${light ? ' brand-light' : ''}`} aria-label="Yongdrel Gyenshog home"><span className="platform-mark"><Ticket size={19}/></span><span><strong>Yongdrel Gyenshog</strong><small>CST Digital Lottery</small></span></Link>
}

async function PlatformHeader({ active = '' }: { active?: string }) {
  const signedIn = Boolean(await readSession())
  return <header className="platform-header"><div className="platform-header-inner"><Brand/><nav className="platform-nav" aria-label="Primary navigation"><Link className={active === 'home' ? 'active' : ''} href="/">Home</Link><Link className={active === 'lotteries' ? 'active' : ''} href="/lotteries">Explore lotteries</Link><Link href="/#how-it-works">How it works</Link><Link className={active === 'results' ? 'active' : ''} href="/results">Results</Link></nav><div className="platform-auth-links">{signedIn ? <LogoutForm/> : <><Link className="plain-link" href="/login">Log in</Link><Link className="gold-link" href="/register">Sign up <ArrowRight size={15}/></Link></>}</div><details className="mobile-nav"><summary aria-label="Open navigation"><Menu size={22}/></summary><nav><Link href="/">Home</Link><Link href="/lotteries">Explore lotteries</Link><Link href="/#how-it-works">How it works</Link><Link href="/results">Results</Link>{signedIn ? <LogoutForm/> : <><Link href="/login">Log in</Link><Link className="mobile-gold" href="/register">Sign up <ArrowRight size={15}/></Link></>}</nav></details></div></header>
}

export function PlatformFooter() {
  return <footer className="platform-footer"><div className="platform-footer-inner"><div><Brand light/><p>For the College of Science and Technology community.</p></div><div><strong>Explore</strong><Link href="/lotteries">Current lotteries</Link><Link href="/results">Published results</Link></div><div><strong>Portals</strong><Link href="/student/dashboard">Student portal</Link><Link href="/organizer/dashboard">Organizer portal</Link></div><div><strong>Institution</strong><span>College of Science and Technology</span><span>Royal University of Bhutan</span><a href="https://www.cst.edu.bt/" target="_blank" rel="noreferrer">CST website <ArrowRight size={13}/></a></div></div><div className="platform-footer-bottom">© 2026 Yongdrel Gyenshog · CST Digital Lottery Platform <span>Royal University of Bhutan</span></div></footer>
}

export function PageFrame({ children, active }: { children: React.ReactNode; active?: string }) {
  return <><PlatformHeader active={active}/>{children}<PlatformFooter/></>
}
