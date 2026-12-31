import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { api } from '../api/client'
import { useSession } from '../api/session'
import type { Page, PatientSummary } from '../api/types'
import { CaretRight, People, PersonAdd, PersonEdit, PersonSearch, Search } from '../components/icons'
import { Alert, Avatar, Empty, Field, PageHead, Pager, QueryState, Tag } from '../components/ui'
import { formatDate, indianMobile, personLine } from '../lib/format'

export function PatientSearchPage() {
  const session = useSession()
  const isDoctor = session.status === 'signedIn' && session.user.role === 'DOCTOR'
  const notice = (useLocation().state as { notice?: string } | null)?.notice
  const [text, setText] = useState('')
  const [term, setTerm] = useState('')
  const [page, setPage] = useState(0)

  useEffect(() => {
    const timer = setTimeout(() => {
      setTerm(text.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [text])

  const numeric = /^[+\d\s()-]+$/.test(term)
  const phone = numeric ? indianMobile(term) : null
  const enabled = !numeric || phone !== null // without a term: all patients
  const query = useQuery({
    queryKey: ['patients', term, page],
    queryFn: () => api.get<Page<PatientSummary>>(`/patients/search?page=${page}${phone ? `&phone=${phone}` : term && `&name=${encodeURIComponent(term)}`}`),
    enabled,
    // keeps the list while turning pages, but never shows the previous search's patients
    placeholderData: (previous, previousQuery) => (previousQuery?.queryKey[1] === term ? keepPreviousData(previous) : undefined),
  })

  return (
    <>
      <PageHead title="Patients" actions={<Link className="button" to="/patients/new" state={{ query: text.trim() }}><PersonAdd />Register patient</Link>}>
        <p className="muted">Search first, so that nobody is registered twice.</p>
      </PageHead>
      {notice && <Alert kind="success">{notice}</Alert>}
      <Field label="Search by name or phone" hint={numeric && !phone ? 'Enter the full 10-digit mobile number' : undefined}>
        {(p) => <div className="search"><Search /><input {...p} type="search" maxLength={150} autoFocus autoComplete="off" placeholder="Ravi or 98765 43210" value={text} onChange={(e) => setText(e.target.value)} /></div>}
      </Field>
      {enabled && <QueryState query={query} />}
      {enabled && query.data && (query.data.items.length === 0
        ? term
          ? <Empty icon={PersonSearch}>No patient of this clinic matches “{term}”.</Empty>
          : <Empty icon={People}>No patients yet. Register the first one.</Empty>
        : (
          <>
            <h2 className="count">{term ? 'Found' : 'All patients'} <Tag tone="quiet">{query.data.totalElements}</Tag></h2>
            <ul className="list">
              {query.data.items.map((patient) => {
                const content = (
                  <>
                    <Avatar name={patient.fullName} />
                    <span className="main">
                      <span><strong>{patient.fullName}</strong> <span className="muted">{personLine(patient)}</span></span>
                      <span className="muted">{patient.phone} · {patient.mrn}{patient.lastVisitAt && ` · Last visit ${formatDate(patient.lastVisitAt)}`}</span>
                    </span>
                  </>
                )
                return isDoctor
                  ? <li key={patient.id}><Link className="row" to={`/patients/${patient.id}`}>{content}<CaretRight /></Link></li>
                  : (
                    <li key={patient.id} className="entry">
                      {content}
                      <Link to={`/patients/${patient.id}/correct`} className="action" aria-label={`Correct details of ${patient.fullName}`}><PersonEdit />Correct details</Link>
                    </li>
                  )
              })}
            </ul>
          </>
        ))}
      {enabled && query.data && <Pager page={page} totalPages={query.data.totalPages} onChange={setPage} />}
    </>
  )
}
