import { useMutation, useQueryClient } from '@tanstack/react-query'
import { UserRoundPlus } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { api, errorMessage } from '../api/client'
import { useSession } from '../api/session'
import type { PatientSummary, RegisterPatient } from '../api/types'
import { BloodGroupField, PatientFields } from '../components/PatientFields'
import { Alert, PageHead } from '../components/ui'
import { usePatientChannel } from '../lib/channel'
import { indianMobile } from '../lib/format'
import { usePatientForm } from '../lib/patientForm'
import { accept, problem, rules } from '../lib/rules'

export function NewPatientPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const session = useSession()
  const { isEmail, by } = usePatientChannel()
  const searched = (useLocation().state as { query?: string } | null)?.query ?? ''
  const searchedPhone = indianMobile(searched)
  const { fields, check } = usePatientForm({
    phone: searchedPhone ?? '',
    fullName: searchedPhone || !/\D/.test(searched) || problem(rules.personName, searched) || accept(rules.personName, '', searched).note ? '' : searched,
    gender: '',
    dateOfBirth: '',
    email: '',
  })
  const [bloodGroup, setBloodGroup] = useState('')
  const [consent, setConsent] = useState(false)

  const register = useMutation({
    mutationFn: (body: RegisterPatient) => api.post<PatientSummary>('/patients', body),
    onSuccess: (patient) => {
      void queryClient.invalidateQueries({ queryKey: ['patients'] })
      if (session.status === 'signedIn' && session.user.role === 'DOCTOR') void navigate(`/patients/${patient.id}`, { replace: true })
      else void navigate('/', { replace: true, state: { notice: `${patient.fullName} is registered as ${patient.mrn}.` } })
    },
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    const details = check(consent && isEmail)
    if (details) register.mutate({ ...details, bloodGroup: bloodGroup || null, messageConsent: consent })
  }

  return (
    <>
      <PageHead title="Register patient"><p className="muted">Read the {isEmail ? 'email address' : 'number'} back to the patient: prescriptions go there.</p></PageHead>
      <form className="card" onSubmit={submit} noValidate>
        <div className="grid">
          <PatientFields {...fields} emailHint={isEmail ? 'Prescriptions and reminders go here' : undefined} />
          <BloodGroupField value={bloodGroup} onChange={setBloodGroup} />
        </div>
        <label className="check">
          <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} />
          <span>The patient agrees to receive prescriptions and reminders {by}</span>
        </label>
        {register.error && <Alert>{errorMessage(register.error)}</Alert>}
        <div className="actions"><button type="submit" disabled={register.isPending}><UserRoundPlus />{register.isPending ? 'Saving…' : 'Register'}</button></div>
      </form>
    </>
  )
}
