import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { api, errorMessage } from '../api/client'
import type { Page, PatientProfile, VisitSummary } from '../api/types'
import { CheckedField } from '../components/CheckedField'
import { ArrowLeft, BloodDrop, CaretRight, Clipboard, Heartbeat, IdCard, Mail, Pencil, Person, PersonEdit, Phone, Plus, Save, Siren, Stethoscope, Warning, WhatsApp, type Icon } from '../components/icons'
import { BloodGroupField } from '../components/PatientFields'
import { Alert, Avatar, Empty, Pager, QueryState, Tile } from '../components/ui'
import { usePatientChannel } from '../lib/channel'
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
      <Link to="/" className="action back"><ArrowLeft />Back to search</Link>
      <PatientHead patient={patient} />
      <MedicalInfo patient={patient} />
      <Consent patient={patient} />
      <h2><Stethoscope />Visits</h2>
      <QueryState query={visits} />
      {visits.data?.items.length === 0 && <Empty icon={Clipboard}>No visits yet.</Empty>}
      {!!visits.data?.items.length && (
        <ul className="list">
          {visits.data.items.map((v) => (
            <li key={v.id}>
              <Link className="row" to={`/visits/${v.id}`}>
                <Tile icon={v.visitType === 'EMERGENCY' ? Siren : Stethoscope} tone={v.visitType === 'EMERGENCY' ? 'rose' : 'teal'} />
                <span className="main">
                  <strong>{v.diagnoses.map((d) => d.name).join(', ') || v.chiefComplaint || visitTypeLabel[v.visitType]}</strong>
                  <span className="muted">{formatDateTime(v.visitDate)} · {visitTypeLabel[v.visitType]} · {v.doctorName}</span>
                </span>
                <CaretRight />
              </Link>
            </li>
          ))}
        </ul>
      )}
      {visits.data && <Pager page={page} totalPages={visits.data.totalPages} onChange={setPage} previous="Newer" next="Older" />}
    </>
  )
}

const ABOUT: [Icon, string, (p: PatientProfile) => string | null][] = [
  [Person, 'Age and sex', personLine], [BloodDrop, 'Blood group', (p) => p.bloodGroup], [Phone, 'Phone', (p) => p.phone],
  [Mail, 'Email', (p) => p.email], [IdCard, 'Patient number', (p) => p.mrn],
]

function PatientHead({ patient }: { patient: PatientProfile }) {
  useEffect(() => {
    document.title = 'Patient · Clinic Portal' // not the name: tabs and the browser history are seen by others
    return () => { document.title = 'Clinic Portal' }
  }, [])
  return (
    <div className="page-head">
      <div className="person">
        <Avatar name={patient.fullName} big />
        <div>
          <h1>{patient.fullName}</h1>
          <ul className="about">
            {ABOUT.map(([Icon, label, value]) => value(patient) && <li key={label}><Icon /><span className="sr">{label}: </span><span>{value(patient)}</span></li>)}
          </ul>
          <Link to={`/patients/${patient.id}/correct`} className="action"><PersonEdit />Correct details</Link>
        </div>
      </div>
      <Link className="button" to={`/patients/${patient.id}/visits/new`}><Plus />New visit</Link>
    </div>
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
        <dl className="health">
          <div className={patient.allergies ? 'alarm' : ''}>
            <dt><Warning />Allergies</dt>
            <dd className={patient.allergies ? 'danger' : 'muted'}>{patient.allergies ?? 'None recorded'}</dd>
          </div>
          <div>
            <dt><Heartbeat />Long-term conditions</dt>
            <dd className={patient.chronicNotes ? '' : 'muted'}>{patient.chronicNotes ?? 'None recorded'}</dd>
          </div>
        </dl>
        <button type="button" className="link" onClick={() => setDraft({ allergies: patient.allergies ?? '', chronicNotes: patient.chronicNotes ?? '', bloodGroup: patient.bloodGroup ?? '' })}><Pencil />Edit allergies and conditions</button>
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
        <button type="submit" disabled={save.isPending}><Save />Save</button>
        <button type="button" className="secondary" onClick={() => setDraft(null)}>Cancel</button>
      </div>
    </form>
  )
}

function Consent({ patient }: { patient: PatientProfile }) {
  const { channel, isEmail, Messages } = usePatientChannel()
  const agreed = patient.messageConsent
  const noAddress = isEmail && !patient.email
  const queryClient = useQueryClient()
  const change = useMutation({
    mutationFn: (granted: boolean) => api.post(`/patients/${patient.id}/consents`, { channel, granted }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['patient', patient.id] }),
  })
  return (
    <section className="card consent">
      <Tile icon={isEmail ? Mail : WhatsApp} tone={agreed ? 'teal' : 'amber'} />
      <span>
        {agreed ? `${Messages} are on: the patient agreed.` : `${Messages} are off: no consent recorded.`}
        {noAddress && <> No email address is recorded. <Link to={`/patients/${patient.id}/correct`}>Add it</Link></>}
      </span>
      <button type="button" className="link" disabled={change.isPending} onClick={() => change.mutate(!agreed)}>
        {agreed ? 'Turn off' : 'Patient agrees, turn on'}
      </button>
      {change.error && <Alert>{errorMessage(change.error)}</Alert>}
    </section>
  )
}
