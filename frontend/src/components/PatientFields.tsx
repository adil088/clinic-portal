import type { Gender } from '../api/types'
import { genderLabel, today } from '../lib/format'
import type { PatientErrors, PatientForm } from '../lib/patientForm'
import { Field } from './ui'

const BLOOD_GROUPS = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-']

export function PatientFields({ form, errors, phoneHint = 'Family members can share one number', onChange }: {
  form: PatientForm
  errors: PatientErrors
  phoneHint?: string
  onChange: (change: Partial<PatientForm>) => void
}) {
  return (
    <>
      <Field label="Mobile number" error={errors.phone} hint={phoneHint}>
        {(p) => <input {...p} type="tel" autoFocus value={form.phone} onChange={(e) => onChange({ phone: e.target.value })} />}
      </Field>
      <Field label="Full name" error={errors.fullName}>
        {(p) => <input {...p} maxLength={150} autoComplete="off" value={form.fullName} onChange={(e) => onChange({ fullName: e.target.value })} />}
      </Field>
      <Field label="Date of birth" error={errors.dateOfBirth} hint="Optional">
        {(p) => <input {...p} type="date" max={today()} value={form.dateOfBirth} onChange={(e) => onChange({ dateOfBirth: e.target.value })} />}
      </Field>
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
