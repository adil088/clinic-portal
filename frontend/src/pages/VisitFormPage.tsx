import { useQuery, useQueryClient } from '@tanstack/react-query'
import { TriangleAlert } from 'lucide-react'
import { useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { api } from '../api/client'
import type { CreateVisit, PatientProfile, Visit, VisitDetails, VisitSaved } from '../api/types'
import { PageHead, QueryState } from '../components/ui'
import { VisitFormView } from '../components/VisitFormView'
import { personLine } from '../lib/format'
import { emptyVisit, fromVisit, type VisitForm } from '../lib/visitForm'

export function NewVisitPage() {
  const { patientId = '' } = useParams()
  return <NewVisit key={patientId} patientId={patientId} />
}

function NewVisit({ patientId }: { patientId: string }) {
  const patient = usePatient(patientId)
  const [requestId] = useState(newRequestId)
  if (!patient.data) return <QueryState query={patient} />
  return (
    <VisitEditor title="New visit" patient={patient.data} submitLabel="Save visit"
      initial={() => emptyVisit(patient.data.lastVisitAt ? 'FOLLOW_UP' : 'NEW')}
      save={(details) => api.post<VisitSaved>('/visits', { patient: { id: patientId }, requestId, ...details } satisfies CreateVisit)} />
  )
}

export function EditVisitPage() {
  const { visitId = '' } = useParams()
  // always the stored version: an old cached copy would overwrite newer changes
  const visit = useQuery({ queryKey: ['visit-edit', visitId], queryFn: () => api.get<Visit>(`/visits/${visitId}`), gcTime: 0, staleTime: Infinity })
  const patient = usePatient(visit.data?.patientId)
  if (!visit.data) return <QueryState query={visit} />
  if (!patient.data) return <QueryState query={patient} />
  return (
    <VisitEditor key={visitId} title="Edit visit" patient={patient.data} submitLabel="Save changes"
      initial={() => fromVisit(visit.data)}
      save={(details) => api.put<VisitSaved>(`/visits/${visitId}`, details)} />
  )
}

const usePatient = (id: string | undefined) =>
  useQuery({ queryKey: ['patient', id], queryFn: () => api.get<PatientProfile>(`/patients/${id}`), enabled: !!id })

/** Saving again after a lost answer must not record the visit twice. The browser has randomUUID only on https and localhost. */
const newRequestId = () => crypto.randomUUID?.()

function VisitEditor({ title, patient, submitLabel, initial, save }: {
  title: string
  patient: PatientProfile
  submitLabel: string
  initial: () => VisitForm
  save: (details: VisitDetails) => Promise<VisitSaved>
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  // eslint-disable-next-line react-hooks/exhaustive-deps -- the form owns its state after the first render
  const start = useMemo(initial, [])
  return (
    <>
      <PageHead title={title}><p className="muted">{[patient.fullName, personLine(patient), patient.mrn].filter(Boolean).join(' · ')}</p></PageHead>
      <div className={`allergy ${patient.allergies ? 'danger' : 'muted'}`}>
        <TriangleAlert />
        <div>
          <strong>Allergies:</strong> {patient.allergies ?? 'none recorded'}
          {patient.chronicNotes && <div><strong>Long-term conditions:</strong> {patient.chronicNotes}</div>}
        </div>
      </div>
      <VisitFormView initial={start} submitLabel={submitLabel} onSave={async (details) => {
        const saved = await save(details)
        return () => {
          for (const key of ['visit', 'patient', 'patient-visits']) void queryClient.invalidateQueries({ queryKey: [key] })
          void queryClient.invalidateQueries({ queryKey: ['patients'] })
          void navigate(`/visits/${saved.visitId}`, { replace: true, state: { saved } })
        }
      }} />
    </>
  )
}
