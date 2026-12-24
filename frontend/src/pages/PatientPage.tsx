import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, errorMessage } from '../api/client'
import type { Page, PatientProfile, VisitSummary } from '../api/types'
import { Alert, Field, QueryState } from '../components/ui'
import { formatDateTime, personLine, visitTypeLabel } from '../lib/format'

export function PatientPage() {
  const { patientId = '' } = useParams()
  return <PatientView key={patientId} id={patientId} />
}

function PatientView({ id }: { id: string }) {
  const [page, setPage] = useState(0)
  const profile = useQuery({ queryKey: ['patient', id], queryFn: () => api.get<PatientProfile>(`/patients/${id}`) })
  const visits = useQuery({
    queryKey: ['patient-visits', id, page],
    queryFn: () => api.get<Page<VisitSummary>>(`/patients/${id}/visits?page=${page}&size=10`),
  })
  if (!profile.data) return <QueryState query={profile} />
  const patient = profile.data
  return (
    <>
      <div className="title-row">
        <div>
          <h1>{patient.fullName}</h1>
          <p className="muted">{[personLine(patient), patient.bloodGroup, patient.phone, patient.mrn].filter(Boolean).join(' · ')}</p>
        </div>
        <Link className="button" to={`/patients/${id}/visits/new`}>New visit</Link>
      </div>
      <MedicalInfo patient={patient} />
      <Consent patient={patient} />
      <h2>Visits</h2>
      <QueryState query={visits} />
      {visits.data?.items.length === 0 && <p className="muted">No visits yet.</p>}
      {!!visits.data?.items.length && (
        <ul className="list">
          {visits.data.items.map((v) => (
            <li key={v.id}>
              <Link to={`/visits/${v.id}`}>
                <span><strong>{v.diagnoses.map((d) => d.name).join(', ') || v.chiefComplaint || visitTypeLabel[v.visitType]}</strong></span>
                <span className="muted">{formatDateTime(v.visitDate)} · {visitTypeLabel[v.visitType]} · {v.doctorName}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {visits.data && visits.data.totalPages > 1 && (
        <div className="pager">
          <button type="button" className="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Newer</button>
          <span>Page {page + 1} of {visits.data.totalPages}</span>
          <button type="button" className="secondary" disabled={page + 1 >= visits.data.totalPages} onClick={() => setPage(page + 1)}>Older</button>
        </div>
      )}
    </>
  )
}

function MedicalInfo({ patient }: { patient: PatientProfile }) {
  const queryClient = useQueryClient()
  const [draft, setDraft] = useState<{ allergies: string; chronicNotes: string } | null>(null)
  const save = useMutation({
    mutationFn: (body: { allergies: string | null; chronicNotes: string | null }) =>
      api.put<PatientProfile>(`/patients/${patient.id}/medical-info`, body),
    onSuccess: (updated) => {
      queryClient.setQueryData(['patient', patient.id], updated)
      setDraft(null)
    },
  })
  if (!draft) {
    return (
      <section className="card">
        <dl className="facts">
          <dt>Allergies</dt><dd className={patient.allergies ? 'danger' : 'muted'}>{patient.allergies ?? 'None recorded'}</dd>
          <dt>Long-term conditions</dt><dd className={patient.chronicNotes ? '' : 'muted'}>{patient.chronicNotes ?? 'None recorded'}</dd>
        </dl>
        <button type="button" className="link" onClick={() => setDraft({ allergies: patient.allergies ?? '', chronicNotes: patient.chronicNotes ?? '' })}>Edit allergies and conditions</button>
      </section>
    )
  }
  return (
    <form className="card" onSubmit={(e) => {
      e.preventDefault()
      save.mutate({ allergies: draft.allergies.trim() || null, chronicNotes: draft.chronicNotes.trim() || null })
    }}>
      <Field label="Allergies">{(p) => <textarea {...p} rows={2} maxLength={5000} autoFocus value={draft.allergies} onChange={(e) => setDraft({ ...draft, allergies: e.target.value })} />}</Field>
      <Field label="Long-term conditions">{(p) => <textarea {...p} rows={2} maxLength={5000} value={draft.chronicNotes} onChange={(e) => setDraft({ ...draft, chronicNotes: e.target.value })} />}</Field>
      {save.error && <Alert>{errorMessage(save.error)}</Alert>}
      <div className="actions">
        <button type="submit" disabled={save.isPending}>Save</button>
        <button type="button" className="secondary" onClick={() => setDraft(null)}>Cancel</button>
      </div>
    </form>
  )
}

function Consent({ patient }: { patient: PatientProfile }) {
  const queryClient = useQueryClient()
  const change = useMutation({
    mutationFn: (granted: boolean) => api.post(`/patients/${patient.id}/consents`, { channel: 'WHATSAPP', granted }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['patient', patient.id] }),
  })
  return (
    <section className="consent">
      <span>{patient.whatsappConsent ? 'WhatsApp messages are on: the patient agreed.' : 'WhatsApp messages are off: no consent recorded.'}</span>
      <button type="button" className="link" disabled={change.isPending} onClick={() => change.mutate(!patient.whatsappConsent)}>
        {patient.whatsappConsent ? 'Turn off' : 'Patient agrees, turn on'}
      </button>
      {change.error && <Alert>{errorMessage(change.error)}</Alert>}
    </section>
  )
}
