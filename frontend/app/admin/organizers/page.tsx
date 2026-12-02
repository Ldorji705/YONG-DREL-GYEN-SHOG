import { AdminOrganizerRequests } from '@/components/admin-organizer-requests'
import { listOrganizerRequests, signOutAdmin } from './actions'
import { readSession } from '@/lib/auth/current-session'
import { redirect } from 'next/navigation'

export const metadata = { title: 'Organizer requests | Yongdrel Gyenshog' }

export default async function OrganizerApplicationAdminPage() {
  const session = await readSession()
  if (session?.role !== 'ADMIN') redirect('/admin/login')
  const result = await listOrganizerRequests('PENDING', 0, '')

  return <main className="portal-content">
    <div className="portal-heading">
      <div>
        <p className="portal-eyebrow">ADMINISTRATION</p>
        <h1>Organizer requests<span>.</span></h1>
        <p>Review requests and make decisions using your administrator account.</p>
      </div>
      <form action={signOutAdmin}>
        <button className="plain-link">Sign out</button>
      </form>
    </div>
    <AdminOrganizerRequests
      initialPage={'data' in result ? result.data : null}
      initialError={'error' in result ? result.error : null}
    />
  </main>
}
