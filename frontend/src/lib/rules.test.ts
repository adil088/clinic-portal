import { describe, expect, test } from 'vitest'
import { accept, problem, rules, type Rule } from './rules'

/** Types one character after the other, as a person does. */
function type(rule: Rule, keys: string) {
  let text = ''
  let note: string | undefined
  for (const key of keys) ({ text, note } = accept(rule, text, text + key))
  return { text, note }
}

describe('typing', () => {
  test('an 11th digit of a mobile number is not taken', () => {
    expect(type(rules.mobile, '98765432101')).toEqual({ text: '9876543210', note: 'A mobile number has only 10 digits' })
    expect(type(rules.mobile, '98a').text).toBe('98')
  })

  test('country code and leading zero are dropped', () => {
    for (const typed of ['+919876543210', '919876543210', '09876543210', '+91 98765-43210']) {
      expect(type(rules.mobile, typed).text).toBe('9876543210')
      expect(accept(rules.mobile, '', typed).text).toBe('9876543210')
    }
  })

  test('a number that starts with 91 is not silently cut to a wrong one', () => {
    const { text } = type(rules.mobile, '91987654321')
    expect(problem(rules.mobile, text, false)).toMatch('without 91')
    expect(problem(rules.mobile, '9198765432')).toBeUndefined()
  })

  test('other fields refuse what does not belong there', () => {
    expect(type(rules.personName, 'Ravi2 Kumar').text).toBe('Ravi Kumar')
    expect(type(rules.pincode, '2290011').text).toBe('229001')
    expect(type(rules.placeName, 'Pune4').text).toBe('Pune')
    expect(type(rules.bloodPressure, '1200/80').text).toBe('120/80')
    expect(type(rules.tempF, '98.67').text).toBe('98.6')
    expect(type(rules.days, '3.5').text).toBe('35')
    expect(type(rules.digits(6), '12 34567').text).toBe('123456')
    expect(type(rules.contact, '(020) 2553-12345').text).toBe('02025531234')
  })

  test('an older record that breaks a rule can still be corrected', () => {
    expect(accept(rules.personName, 'Ravi 22', 'Ravi 2')).toEqual({ text: 'Ravi 2' })
    expect(problem(rules.personName, 'Ravi 2')).toBeDefined()
  })
})

describe('errors', () => {
  test('certain ones show at once, unfinished text only later', () => {
    expect(problem(rules.mobile, '5', false)).toBeDefined()
    expect(problem(rules.mobile, '98765', false)).toBeUndefined()
    expect(problem(rules.mobile, '98765')).toBeDefined()
    expect(problem(rules.days, '366', false)).toBeDefined()
    expect(problem(rules.pulse, '8', false)).toBeUndefined()
    expect(problem(rules.pulse, '8')).toBeDefined()
    expect(problem(rules.birthDate, '2999-01-01', false)).toBeDefined()
  })

  test.each<[Rule, string[], string[]]>([
    [rules.contact, ['9876543210', '02025531234', '2025531234'], ['25531234', '0987']],
    [rules.personName, ['Dr. Asha Mehta', "D'Souza", 'Ramesh S/O Suresh', 'José'], ['R', 'रवि', 'Ravi 2', '..']],
    [rules.email, ['a.b+c@clinic.co.in'], ['a', 'a@b', 'a@b@c.in', 'a b@']],
    [rules.pincode, ['411001'], ['011001', '4110']],
    [rules.bloodPressure, ['120/80', '90/60'], ['120', '80/120', '400/80', '120/5']],
    [rules.registrationNo(50), ['MH-12345', '2342342344'], ['MH', 'MH#1']],
    [rules.fee, ['0', '500', '99.50', '100000'], ['100001', '1.555']],
    [rules.weightKg, ['3.125', '70'], ['0', '401']],
    [rules.frequency, ['1-0-1', 'sos', '½-0-½'], ['1', 'often']],
    [rules.newPassword, ['Str0ng#Pass'], ['short', 'pässwörter1']],
    [rules.followUp('2020-01-01'), ['2020-01-01'], ['2020-01-02', '2999-01-01']],
    [rules.birthDate, ['1988-04-12'], ['1850-01-01', '2999-01-01']],
  ])('%#', (rule, good, bad) => {
    for (const text of good) expect(problem(rule, text), text).toBeUndefined()
    for (const text of bad) expect(problem(rule, text), text).toBeDefined()
  })
})
