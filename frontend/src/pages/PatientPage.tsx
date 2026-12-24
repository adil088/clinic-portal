import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { api, errorMessage } from '../api/client'
import type { Page, PatientProfile, VisitSummary } from '../api/types'
import { CheckedField } from '../components/CheckedField'
import { BloodGroupField } from '../components/PatientFields'
import { Alert, Pager, QueryState } from '../components/ui'
import { formatDateTime, personLine, visitTypeLabel } from '../lib/format'
import { rules } from '../lib/rules'

export function PatientPage() {
  const { patientId = '' } = useParams()
  return <PatientView key={patientId} id={patientId} />
}

function PatientView({ id }: { id: string }) {
  const [page, setPage] = useState(0)
  const notice = (useLocation().state as { notice?: string } | null)?.notice
  const profile = useQuery({ queryKey: ['patient', id], queryFn: () => api.get<PatientProfile>(`/patients/${id}`) })
  const visits = useQuery({
    queryKey: ['patient-visits', id, page],
    queryFn: () => api.get<Page<VisitSummary>>(`/patients/${id}/visits?page=${page}&size=10`),
  })
  if (!profile.data) return <QueryState query={profile} />
  const patient = profile.data
  return (
    <>
      {notice && <Alert kind="success">{notice}</Alert>}
      <div className="title-row">
        <div>
          <h1>{patient.fullName}</h1>
          <p className="muted">{[personLine(patient), patient.bloodGroup, patient.phone, patient.mrn].filter(Boolean).join(' · ')}</p>
          <Link to={`/patients/${id}/correct`}>Correct details</Link>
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
      {visits.data && <Pager page={page} totalPages={visits.data.totalPages} onChange={setPage} previous="Newer" next="Older" />}
    </>
  )
}

function MedicalInfo({ patient }: { patient: PatientProfile }) {
  const queryClient = useQueryClient()
  const [draft, setDraft] = useState<{ allergies: string; chronicNotes: string; bloodGroup: string } | null>(null)
  const save = useMutation({
    mutationFn: (body: Pick<PatientProfile, 'allergies' | 'chronicNotes' | 'bloodGroup' | 'abhaId'>) =>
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
        <button type="button" className="link" onClick={() => setDraft({ allergies: patient.allergies ?? '', chronicNotes: patient.chronicNotes ?? '', bloodGroup: patient.bloodGroup ?? '' })}>Edit allergies and conditions</button>
      </section>
    )
  }
  return (
    <form className="card" onSubmit={(e) => {
      e.preventDefault()
      save.mutate({
        allergies: draft.allergies.trim() || null, chronicNotes: draft.chronicNotes.trim() || null,
        bloodGroup: draft.bloodGroup || null, abhaId: patient.abhaId,
      })
    }}>
      <CheckedField label="Allergies" rule={rules.anyText(5000)} rows={2} autoFocus value={draft.allergies} onChange={(allergies) => setDraft({ ...draft, allergies })} />
      <CheckedField label="Long-term conditions" rule={rules.anyText(5000)} rows={2} value={draft.chronicNotes} onChange={(chronicNotes) => setDraft({ ...draft, chronicNotes })} />
      <div className="narrow"><BloodGroupField value={draft.bloodGroup} onChange={(bloodGroup) => setDraft({ ...draft, bloodGroup })} /></div>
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
