'use client'

import { useState } from 'react'
import { ChevronDown, Search } from 'lucide-react'
import { EventList } from '@/components/event-list'
import type { EventDetails } from '@/lib/api/events'

export function LotteryBrowser({ events, basePath = '/lotteries' }: { events: EventDetails[]; basePath?: string }) {
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [sort, setSort] = useState('closing')
  const matching = events.filter(event =>
    (!status || event.status === status) &&
    (event.title + ' ' + (event.description ?? '')).toLowerCase().includes(query.trim().toLowerCase()))
  if (sort === 'price') matching.sort((a, b) => (a.ticketPrice ?? Infinity) - (b.ticketPrice ?? Infinity))

  return <>
    <div className="browse-controls">
      <label className="browse-search"><Search size={18}/><input data-cy="event-search" aria-label="Search events" placeholder="Search events" value={query} onChange={e => setQuery(e.target.value)}/></label>
      <label className="browse-select"><span>Status</span><div>
        <select value={status} onChange={e => setStatus(e.target.value)}>
          <option value="">All statuses</option><option value="ACTIVE">Active</option>
          <option value="SCHEDULED">Upcoming</option><option value="COMPLETED">Completed</option>
        </select><ChevronDown size={15}/></div></label>
      <label className="browse-select"><span>Sort by</span><div>
        <select value={sort} onChange={e => setSort(e.target.value)}>
          <option value="closing">Closing soon</option><option value="price">Price: low to high</option>
        </select><ChevronDown size={15}/></div></label>
    </div>
    {events.length && !matching.length ? <section className="listing-empty"><h2>No matching events</h2></section>
      : <EventList events={matching} basePath={basePath}/>}
  </>
}
