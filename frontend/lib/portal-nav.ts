// Single source of truth for navigation inside the signed-in portals.
// Only logout (handled by /api/auth/logout) may leave a portal.

export type PortalRole = 'student' | 'organizer'
export type PortalNavItem = { href: string; label: string; section: string }

export const studentRoutes = {
  dashboard: '/student/dashboard',
  lotteries: '/student/lotteries',
  howItWorks: '/student/how-it-works',
  results: '/student/results',
  orders: '/student/orders',
  tickets: '/student/tickets',
  winnings: '/student/winnings',
} as const

export const organizerRoutes = {
  dashboard: '/organizer/dashboard',
  events: '/organizer/events',
  payments: '/organizer/payments',
  draws: '/organizer/draws',
  winners: '/organizer/winners',
} as const

const navigation: Record<PortalRole, { home: string; links: PortalNavItem[]; sidebar: PortalNavItem[] }> = {
  student: {
    home: studentRoutes.dashboard,
    links: [
      { href: studentRoutes.dashboard, label: 'Home', section: 'dashboard' },
      { href: studentRoutes.lotteries, label: 'Explore lotteries', section: 'lotteries' },
      { href: studentRoutes.howItWorks, label: 'How it works', section: 'how-it-works' },
      { href: studentRoutes.results, label: 'Results', section: 'results' },
    ],
    sidebar: [],
  },
  organizer: {
    home: organizerRoutes.dashboard,
    // The organizer navbar shows only the logo and Log out.
    links: [],
    sidebar: [
      { href: organizerRoutes.dashboard, label: 'Overview', section: 'dashboard' },
      { href: organizerRoutes.events, label: 'Events', section: 'events' },
      { href: organizerRoutes.payments, label: 'Payments', section: 'payments' },
      { href: organizerRoutes.draws, label: 'Draw management', section: 'draws' },
      { href: organizerRoutes.winners, label: 'Winners', section: 'winners' },
    ],
  },
}

export function portalNav(role: PortalRole) {
  return navigation[role]
}
