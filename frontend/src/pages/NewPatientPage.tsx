import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { api, errorMessage } from '../api/client'
import { useSession } from '../api/session'
import type { Gender, PatientSummary, RegisterPatient } from '../api/types'
import { Alert, Field } from '../components/ui'
import { genderLabel, indianMobile, isPrintable, NOT_PRINTABLE, today } from '../lib/format'

const BLOOD_GROUPS = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-']

export function NewPatientPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const session = useSession()
  const searched = (useLocation().state as { query?: string } | null)?.query ?? ''
  const searchedPhone = indianMobile(searched)
  const [phone, setPhone] = useState(searchedPhone ?? '')
  const [fullName, setFullName] = useState(searchedPhone || /^[+\d\s()-]*$/.test(searched) ? '' : searched)
  const [gender, setGender] = useState<Gender | ''>('')
  const [dateOfBirth, setDateOfBirth] = useState('')
  const [bloodGroup, setBloodGroup] = useState('')
  const [consent, setConsent] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})

  const register = useMutation({
    mutationFn: (body: RegisterPatient) => api.post<PatientSummary>('/patients', body),
    onSuccess: (patient) => {
      void queryClient.invalidateQueries({ queryKey: ['patients'] })
      if (session.status === 'signedIn' && session.user.role === 'DOCTOR') void navigate(`/patients/${patient.id}`, { replace: true })
      else void navigate('/', { replace: true, state: { registered: patient } })
    },
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    const mobile = indianMobile(phone)
    const found: Record<string, string> = {}
    if (!mobile) found.phone = 'Enter a 10-digit mobile number'
    if (!fullName.trim()) found.fullName = 'Enter the name'
    else if (!isPrintable(fullName)) found.fullName = NOT_PRINTABLE
    if (dateOfBirth > today()) found.dateOfBirth = 'Cannot be in the future'
    setErrors(found)
    if (!mobile || Object.keys(found).length) return
    register.mutate({
      phone: mobile, fullName: fullName.trim(), gender: gender || null, dateOfBirth: dateOfBirth || null,
      bloodGroup: bloodGroup || null, whatsappConsent: consent,
    })
  }

  return (
    <>
      <h1>Register patient</h1>
      <form className="card" onSubmit={submit} noValidate>
        <div className="grid">
          <Field label="Mobile number" error={errors.phone} hint="Family members can share one number">
            {(p) => <input {...p} type="tel" autoFocus value={phone} onChange={(e) => setPhone(e.target.value)} />}
          </Field>
          <Field label="Full name" error={errors.fullName}>
            {(p) => <input {...p} maxLength={150} autoComplete="off" value={fullName} onChange={(e) => setFullName(e.target.value)} />}
          </Field>
          <Field label="Date of birth" error={errors.dateOfBirth} hint="Optional">
            {(p) => <input {...p} type="date" max={today()} value={dateOfBirth} onChange={(e) => setDateOfBirth(e.target.value)} />}
          </Field>
          <Field label="Sex">
            {(p) => (
              <select {...p} value={gender} onChange={(e) => setGender(e.target.value as Gender | '')}>
                <option value="">Not recorded</option>
                {Object.entries(genderLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            )}
          </Field>
          <Field label="Blood group">
            {(p) => (
              <select {...p} value={bloodGroup} onChange={(e) => setBloodGroup(e.target.value)}>
                <option value="">Not recorded</option>
                {BLOOD_GROUPS.map((g) => <option key={g}>{g}</option>)}
              </select>
            )}
          </Field>
        </div>
        <label className="check">
          <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} />
          <span>The patient agrees to receive prescriptions and reminders on WhatsApp</span>
        </label>
        {register.error && <Alert>{errorMessage(register.error)}</Alert>}
        <div className="actions"><button type="submit" disabled={register.isPending}>{register.isPending ? 'Saving…' : 'Register'}</button></div>
      </form>
    </>
  )
}
