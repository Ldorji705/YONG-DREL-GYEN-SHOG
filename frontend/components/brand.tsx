import Link from 'next/link'
import { Ticket } from 'lucide-react'

function label(href: string) {
  if (href.startsWith('/organizer/')) return 'Yongdrel Gyenshog organizer dashboard'
  if (href.startsWith('/student/')) return 'Yongdrel Gyenshog student dashboard'
  return 'Yongdrel Gyenshog home'
}

export function Brand({ href = '/#home' }: { href?: string }) {
  return <Link href={href} className="brand" aria-label={label(href)}>
    <span className="brand-mark"><Ticket size={20} strokeWidth={1.8}/></span>
    <span><strong>Yongdrel Gyenshog</strong><small>CST Digital Lottery</small></span>
  </Link>
}
