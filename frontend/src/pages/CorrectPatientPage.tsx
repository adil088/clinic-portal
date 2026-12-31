import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { api, errorMessage } from '../api/client'
import { useSession } from '../api/session'
import type { PatientDetails, PatientSummary } from '../api/types'
import { Save } from '../components/icons'
import { PatientFields } from '../components/PatientFields'
import { Alert, PageHead, QueryState } from '../components/ui'
import { usePatientChannel } from '../lib/channel'
import { indianMobile } from '../lib/format'
import { usePatientForm } from '../lib/patientForm'

export function CorrectPatientPage() {
  const { patientId = '' } = useParams()
  const query = useQuery({
    queryKey: ['patient-summary', patientId],
    queryFn: () => api.get<PatientSummary>(`/patients/${patientId}/summary`),
    gcTime: 0, // always start from what is stored now
  })
  return (
    <>
      <PageHead title="Correct patient details" />
      {query.data ? <CorrectionForm key={patientId} patient={query.data} /> : <QueryState query={query} />}
    </>
  )
}

function CorrectionForm({ patient }: { patient: PatientSummary }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const session = useSession()
  const { isEmail } = usePatientChannel()
  const { fields, check } = usePatientForm({
    phone: indianMobile(patient.phone) ?? patient.phone, fullName: patient.fullName, gender: patient.gender ?? '', dateOfBirth: patient.dateOfBirth ?? '',
    email: patient.email ?? '',
  })
  const back = session.status === 'signedIn' && session.user.role === 'DOCTOR' ? `/patients/${patient.id}` : '/'

  const save = useMutation({
    mutationFn: (body: PatientDetails) => api.put<PatientSummary>(`/patients/${patient.id}`, body),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries() // visits and reminders show the name and number too
      void navigate(back, { replace: true, state: { notice: `The details of ${updated.fullName} (${updated.mrn}) are saved.` } })
    },
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    const details = check()
    if (details) save.mutate(details)
  }

  return (
    <form className="card" onSubmit={submit} noValidate>
      <p className="muted">{patient.mrn}. Only correct the same person here. Register another family member as a new patient.</p>
      <div className="grid">
        <PatientFields {...fields}
          phoneHint={isEmail ? undefined : 'Prescriptions and reminders go to this number'}
          emailHint={isEmail ? 'Prescriptions and reminders go here, if the patient agreed' : undefined} />
      </div>
      <p className="hint">Messages that were already sent are not repeated. A doctor can send a prescription again from the visit.</p>
      {save.error && <Alert>{errorMessage(save.error)}</Alert>}
      <div className="actions">
        <button type="submit" disabled={save.isPending}><Save />{save.isPending ? 'Saving…' : 'Save details'}</button>
        <button type="button" className="secondary" onClick={() => void navigate(back, { replace: true })}>Cancel</button>
      </div>
    </form>
  )
}
