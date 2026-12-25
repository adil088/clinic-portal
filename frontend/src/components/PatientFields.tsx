import type { Gender } from '../api/types'
import { genderLabel, today } from '../lib/format'
import type { PatientErrors, PatientForm } from '../lib/patientForm'
import { oldestBirthDate, rules } from '../lib/rules'
import { CheckedField } from './CheckedField'
import { Field } from './ui'

const BLOOD_GROUPS = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-']

export function PatientFields({ form, errors, phoneHint = 'Family members can share one number', emailHint = 'Optional', onChange }: {
  form: PatientForm
  errors: PatientErrors
  phoneHint?: string
  emailHint?: string
  onChange: (change: Partial<PatientForm>) => void
}) {
  return (
    <>
      <CheckedField label="Mobile number" error={errors.phone} hint={phoneHint} rule={rules.mobile} prefix="+91" type="tel" autoFocus required
        value={form.phone} onChange={(phone) => onChange({ phone })} />
      <CheckedField label="Full name" error={errors.fullName} rule={rules.personName} autoComplete="off" required
        value={form.fullName} onChange={(fullName) => onChange({ fullName })} />
      <CheckedField label="Email" error={errors.email} hint={emailHint} rule={rules.email} type="email" autoComplete="off"
        value={form.email} onChange={(email) => onChange({ email })} />
      <CheckedField label="Date of birth" error={errors.dateOfBirth} hint="Optional" rule={rules.birthDate} type="date" min={oldestBirthDate()} max={today()}
        value={form.dateOfBirth} onChange={(dateOfBirth) => onChange({ dateOfBirth })} />
      <Field label="Sex">
        {(p) => (
          <select {...p} value={form.gender} onChange={(e) => onChange({ gender: e.target.value as Gender | '' })}>
            <option value="">Not recorded</option>
            {Object.entries(genderLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        )}
      </Field>
    </>
  )
}

export function BloodGroupField({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  return (
    <Field label="Blood group">
      {(p) => (
        <select {...p} value={value} onChange={(e) => onChange(e.target.value)}>
          <option value="">Not recorded</option>
          {BLOOD_GROUPS.map((g) => <option key={g}>{g}</option>)}
        </select>
      )}
    </Field>
  )
}
