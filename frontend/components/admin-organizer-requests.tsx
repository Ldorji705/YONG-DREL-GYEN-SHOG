'use client'

import { FormEvent, useState, useTransition } from 'react'
import {
  approveOrganizerRequest,
  listOrganizerRequests,
  rejectOrganizerRequest,
  type AdminOrganizerRequest,
  type OrganizerRequestPage,
} from '@/app/admin/organizers/actions'

const tabs = ['PENDING', 'APPROVED', 'REJECTED'] as const
type RequestStatus = typeof tabs[number]

export function AdminOrganizerRequests({
  initialPage,
  initialError,
}: {
  initialPage: OrganizerRequestPage | null
  initialError: string | null
}) {
  const [status, setStatus] = useState<RequestStatus>('PENDING')
  const [page, setPage] = useState<OrganizerRequestPage | null>(initialPage)
  const [pageNumber, setPageNumber] = useState(0)
  const [email, setEmail] = useState('')
  const [appliedEmail, setAppliedEmail] = useState('')
  const [error, setError] = useState(initialError)
  const [notice, setNotice] = useState('')
  const [loading, startTransition] = useTransition()

  function load(nextStatus: RequestStatus, nextPage: number, nextEmail: string) {
    setError(null)
    setNotice('')
    startTransition(async () => {
      const result = await listOrganizerRequests(nextStatus, nextPage, nextEmail)
      if ('error' in result) {
        setError(result.error)
        setPage(null)
        return
      }
      setPage(result.data)
      setStatus(nextStatus)
      setPageNumber(nextPage)
      setAppliedEmail(nextEmail)
    })
  }

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    load(status, 0, email.trim())
  }

  function decide(application: AdminOrganizerRequest, action: 'approve' | 'reject') {
    let reason = ''
    if (action === 'approve') {
      if (!window.confirm(`Approve ${application.fullName} as an organizer for ${application.organizationName}?`)) return
    } else {
      const entered = window.prompt('Optional rejection reason:')
      if (entered === null) return
      reason = entered.trim()
      if (!window.confirm(`Reject the organizer request from ${application.email}?`)) return
    }
    setError(null)
    setNotice('')
    startTransition(async () => {
      const result = action === 'approve'
        ? await approveOrganizerRequest(application.id)
        : await rejectOrganizerRequest(application.id, reason)
      if ('error' in result) {
        setError(result.error)
        return
      }
      setNotice(action === 'approve' ? 'Organizer approved.' : 'Organizer request rejected.')
      const refreshed = await listOrganizerRequests(status, pageNumber, appliedEmail)
      if ('error' in refreshed) {
        setError(refreshed.error)
        return
      }
      if (pageNumber > 0 && pageNumber >= refreshed.data.totalPages) {
        const previousPage = pageNumber - 1
        const previous = await listOrganizerRequests(status, previousPage, appliedEmail)
        if ('error' in previous) {
          setError(previous.error)
          return
        }
        setPageNumber(previousPage)
        setPage(previous.data)
        return
      }
      setPage(refreshed.data)
    })
  }

  return <section aria-busy={loading}>
    <div role="tablist" aria-label="Organizer request status" className="portal-actions">
      {tabs.map(tab => <button
        key={tab}
        type="button"
        role="tab"
        aria-selected={status === tab}
        className={status === tab ? 'detail-cta' : 'plain-link'}
        disabled={loading}
        onClick={() => load(tab, 0, appliedEmail)}
      >{tab.charAt(0) + tab.slice(1).toLowerCase()}</button>)}
    </div>
    <form className="portal-actions" onSubmit={search}>
      <label htmlFor="organizer-email-search">Search by email</label>
      <input id="organizer-email-search" type="search" value={email} maxLength={254}
        onChange={event => setEmail(event.target.value)} placeholder="name@example.com"/>
      <button className="plain-link" disabled={loading}>Search</button>
      {appliedEmail && <button className="plain-link" type="button" disabled={loading}
        onClick={() => { setEmail(''); load(status, 0, '') }}>Clear</button>}
    </form>
    {notice && <p role="status">{notice}</p>}
    {error && <p role="alert">{error}</p>}
    {loading && <p role="status">Loading organizer requests…</p>}
    {!loading && page && page.items.length === 0 && <section className="portal-panel">
      <h2>No {status.toLowerCase()} organizer requests</h2>
      <p>{appliedEmail ? 'Try another email search.' : 'Requests in this status will appear here.'}</p>
    </section>}
    {!loading && page && page.items.length > 0 && <div className="listing-grid">
      {page.items.map(application => <article className="portal-panel" key={application.id}>
        <p className="portal-eyebrow">{application.status}</p>
        <h2>{application.organizationName}</h2>
        <dl>
          <dt>Applicant</dt><dd>{application.fullName}</dd>
          <dt>Email</dt><dd>{application.email}</dd>
          <dt>Organization type</dt><dd>{application.organizationType}</dd>
          <dt>Date requested</dt><dd><time dateTime={application.requestedAt}>{new Date(application.requestedAt).toLocaleString()}</time></dd>
          {application.rejectionReason && <><dt>Rejection reason</dt><dd>{application.rejectionReason}</dd></>}
        </dl>
        {status === 'PENDING' && <div className="portal-actions">
          <button type="button" className="detail-cta" disabled={loading}
            onClick={() => decide(application, 'approve')}>Approve</button>
          <button type="button" className="plain-link" disabled={loading}
            onClick={() => decide(application, 'reject')}>Reject</button>
        </div>}
      </article>)}
    </div>}
    {page && page.totalPages > 1 && <nav aria-label="Organizer request pages" className="portal-actions">
      <button type="button" className="plain-link" disabled={loading || pageNumber === 0}
        onClick={() => load(status, pageNumber - 1, appliedEmail)}>Previous</button>
      <span>Page {pageNumber + 1} of {page.totalPages}</span>
      <button type="button" className="plain-link" disabled={loading || !page.hasNext}
        onClick={() => load(status, pageNumber + 1, appliedEmail)}>Next</button>
    </nav>}
  </section>
}
