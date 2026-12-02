import { redirect } from 'next/navigation'
import { AdminLoginForm } from '@/components/admin-login-form'
import { readSession } from '@/lib/auth/current-session'

export const metadata = { title: 'Admin sign in | Yongdrel Gyenshog' }

export default async function AdminLoginPage() {
  if ((await readSession())?.role === 'ADMIN') redirect('/admin/organizers')
  return <main className="portal-content">
    <section className="portal-panel">
      <p className="portal-eyebrow">ADMINISTRATION</p>
      <h1>Administrator sign in</h1>
      <p>Use an administrator account issued by Auth Service.</p>
      <AdminLoginForm/>
    </section>
  </main>
}
