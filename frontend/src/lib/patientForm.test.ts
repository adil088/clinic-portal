import { expect, test } from 'vitest'
import { readPatient } from './patientForm'

const form = { phone: '+91 98765 43210', fullName: ' Ravi Kumar ', gender: '' as const, dateOfBirth: '', email: '' }

test('the email address is required only for messages by email', () => {
  expect(readPatient(form, true).errors.email).toContain('Enter the email address')
  expect(readPatient({ ...form, email: 'ravi@test' }).errors.email).toContain('name@example.com')
  expect(readPatient({ ...form, email: ' ravi@test.in ' }, true).details?.email).toBe('ravi@test.in')
})

test('empty optional fields are sent as null', () => {
  expect(readPatient(form)).toEqual({
    details: { phone: '9876543210', fullName: 'Ravi Kumar', gender: null, dateOfBirth: null, email: null }, errors: {},
  })
})

test('every wrong field is reported', () => {
  const { details, errors } = readPatient({ ...form, phone: '12345', fullName: 'रवि', dateOfBirth: '2999-01-01' })
  expect(details).toBeNull()
  expect(Object.keys(errors)).toEqual(['phone', 'fullName', 'dateOfBirth'])
})
