import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { api } from '../api/client'
import { useSession } from '../api/session'
import type { Page, PatientSummary } from '../api/types'
import { Alert, Field, QueryState } from '../components/ui'
import { formatDate, indianMobile, personLine } from '../lib/format'

export function PatientSearchPage() {
  const session = useSession()
  const isDoctor = session.status === 'signedIn' && session.user.role === 'DOCTOR'
  const registered = (useLocation().state as { registered?: PatientSummary } | null)?.registered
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
  const enabled = numeric ? phone !== null : term.length >= 2
  const query = useQuery({
    queryKey: ['patients', term, page],
    queryFn: () => api.get<Page<PatientSummary>>(`/patients/search?${phone ? `phone=${phone}` : `name=${encodeURIComponent(term)}`}&page=${page}`),
    enabled,
    // keeps the list while turning pages, but never shows the previous search's patients
    placeholderData: (previous, previousQuery) => (previousQuery?.queryKey[1] === term ? keepPreviousData(previous) : undefined),
  })

  return (
    <>
      <div className="title-row">
        <h1>Patients</h1>
        <Link className="button" to="/patients/new" state={{ query: term }}>Register patient</Link>
      </div>
      {registered && <Alert kind="success">{registered.fullName} is registered as {registered.mrn}.</Alert>}
      <Field label="Search by name or phone" hint={numeric && !phone ? 'Enter the full 10-digit mobile number' : undefined}>
        {(p) => <input {...p} type="search" autoFocus autoComplete="off" placeholder="Ravi or 98765 43210" value={text} onChange={(e) => setText(e.target.value)} />}
      </Field>
      {enabled && <QueryState query={query} />}
      {enabled && query.data && (query.data.items.length === 0
        ? <p className="muted" role="status">No patient of this clinic matches “{term}”.</p>
        : (
          <ul className="list">
            {query.data.items.map((patient) => {
              const content = (
                <>
                  <span><strong>{patient.fullName}</strong> <span className="muted">{personLine(patient)}</span></span>
                  <span className="muted">{patient.phone} · {patient.mrn}{patient.lastVisitAt && ` · Last visit ${formatDate(patient.lastVisitAt)}`}</span>
                </>
              )
              return <li key={patient.id}>{isDoctor ? <Link to={`/patients/${patient.id}`}>{content}</Link> : <div>{content}</div>}</li>
            })}
          </ul>
        ))}
      {enabled && query.data && query.data.totalPages > 1 && (
        <div className="pager">
          <button type="button" className="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
          <span>Page {page + 1} of {query.data.totalPages}</span>
          <button type="button" className="secondary" disabled={page + 1 >= query.data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
        </div>
      )}
    </>
  )
}
