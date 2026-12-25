import { useState } from 'react'
import type { Gender, PatientDetails } from '../api/types'
import { indianMobile } from './format'
import { problem, rules } from './rules'

export interface PatientForm {
  phone: string
  fullName: string
  gender: Gender | ''
  dateOfBirth: string
  email: string
}

export type PatientErrors = Partial<Record<keyof PatientForm, string>>

/** `details` is what the server needs, or null if there are errors. */
export function readPatient(form: PatientForm, needsEmail = false): { details: PatientDetails | null; errors: PatientErrors } {
  const phone = indianMobile(form.phone) ?? form.phone.trim()
  const fullName = form.fullName.trim()
  const errors: PatientErrors = {}
  const add = (field: keyof PatientErrors, error: string | undefined) => { if (error) errors[field] = error }
  add('phone', phone ? problem(rules.mobile, phone) : 'Enter a 10-digit mobile number')
  add('fullName', fullName ? problem(rules.personName, fullName) : 'Enter the name')
  add('dateOfBirth', problem(rules.birthDate, form.dateOfBirth))
  const email = form.email.trim()
  add('email', !email && needsEmail ? 'Enter the email address, or remove the tick below' : problem(rules.email, email))
  if (Object.keys(errors).length) return { details: null, errors }
  return { details: { phone, fullName, gender: form.gender || null, dateOfBirth: form.dateOfBirth || null, email: email || null }, errors }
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
    check(needsEmail = false) {
      const result = readPatient(form, needsEmail)
      setErrors(result.errors)
      return result.details
    },
  }
}
