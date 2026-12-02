import { describe, expect, it } from 'vitest'
import { portalNav, type PortalRole } from './portal-nav'

const roles: PortalRole[] = ['student', 'organizer']

describe('portal navigation', () => {
  it('gives students in-portal navbar links', () => {
    expect(portalNav('student').links.map(link => [link.label, link.href])).toEqual([
      ['Home', '/student/dashboard'],
      ['Explore lotteries', '/student/lotteries'],
      ['How it works', '/student/how-it-works'],
      ['Results', '/student/results'],
    ])
  })

  it('gives organizers no navbar links and an in-portal sidebar', () => {
    const nav = portalNav('organizer')
    expect(nav.links).toEqual([])
    expect(nav.sidebar.map(link => link.href)).toEqual([
      '/organizer/dashboard', '/organizer/events', '/organizer/payments', '/organizer/draws', '/organizer/winners',
    ])
  })

  it('sends the logo to each role dashboard', () => {
    expect(portalNav('student').home).toBe('/student/dashboard')
    expect(portalNav('organizer').home).toBe('/organizer/dashboard')
  })

  it.each(roles)('never links %s users to the public site', role => {
    const nav = portalNav(role)
    const prefix = role === 'student' ? '/student/' : '/organizer/'
    for (const href of [nav.home, ...nav.links.map(l => l.href), ...nav.sidebar.map(l => l.href)]) {
      expect(href).not.toBe('/')
      expect(href.startsWith('/#')).toBe(false)
      expect(href.startsWith(prefix)).toBe(true)
    }
  })
})
