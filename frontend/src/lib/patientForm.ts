import { useState } from 'react'
import type { Gender, PatientDetails } from '../api/types'
import { indianMobile, isPrintable, NOT_PRINTABLE, today } from './format'

export interface PatientForm {
  phone: string
  fullName: string
  gender: Gender | ''
  dateOfBirth: string
}

export type PatientErrors = Partial<Record<keyof PatientForm, string>>

/** `details` is what the server needs, or null if there are errors. */
export function readPatient(form: PatientForm): { details: PatientDetails | null; errors: PatientErrors } {
  const phone = indianMobile(form.phone)
  const fullName = form.fullName.trim()
  const errors: PatientErrors = {}
  if (!phone) errors.phone = 'Enter a 10-digit mobile number'
  if (!fullName) errors.fullName = 'Enter the name'
  else if (!isPrintable(fullName)) errors.fullName = NOT_PRINTABLE
  if (form.dateOfBirth > today()) errors.dateOfBirth = 'Cannot be in the future'
  if (!phone || Object.keys(errors).length) return { details: null, errors }
  return { details: { phone, fullName, gender: form.gender || null, dateOfBirth: form.dateOfBirth || null }, errors }
}

/** The form's state; an error disappears as soon as its field is changed. */
export function usePatientForm(initial: PatientForm) {
  const [form, setForm] = useState(initial)
  const [errors, setErrors] = useState<PatientErrors>({})
  return {
    fields: {
      form,
      errors,
      onChange(change: Partial<PatientForm>) {
        setForm({ ...form, ...change })
        setErrors(Object.fromEntries(Object.entries(errors).filter(([field]) => !(field in change))))
      },
    },
    /** Shows the errors, or returns what to send. */
    check() {
      const result = readPatient(form)
      setErrors(result.errors)
      return result.details
    },
  }
}
