import { afterAll, beforeAll, describe, expect, test, vi } from 'vitest'
import { age, formatHour, indianMobile, isPrintable, recentMonths, today, toLocalInput } from './format'
import { suggestPassword, texts } from './forms'
import { emptyItem, emptyVisit, toRequest, validateVisit, type VisitForm } from './visitForm'

const DAY = '2026-12-24'
const visit = (changes: Partial<VisitForm>): VisitForm => ({ ...emptyVisit('NEW'), chiefComplaint: 'Fever', ...changes })
const item = (changes: object) => ({
  ...emptyItem(),
  medicine: { id: 1, text: 'Crocin (500 mg)' },
  frequency: '1-0-1',
  days: '5',
  ...changes,
})

describe('format', () => {
  const now = new Date(2026, 11, 24, 1, 0)

  test('age in days, months and years', () => {
    expect(age('2026-12-20', now)).toBe('4 days')
    expect(age('2026-11-25', now)).toBe('29 days')
    expect(age('2026-11-24', now)).toBe('1 month')
    expect(age('2022-01-10', now)).toBe('59 months')
    expect(age('1988-12-25', now)).toBe('37 years')
    expect(age('1988-12-24', now)).toBe('38 years')
  })

  test('today is the local day', () => expect(today(now)).toBe(DAY))

  test('recent months cross the year, also from the 31st', () => {
    expect(recentMonths(3, new Date(2027, 0, 31))).toEqual(['2027-01', '2026-12', '2026-11'])
  })

  test('hours', () => expect([0, 9, 12, 20].map(formatHour)).toEqual(['12 am', '9 am', '12 pm', '8 pm']))

  test('datetime-local value', () => expect(toLocalInput(now)).toBe('2026-12-24T01:00'))

  test('mobile numbers', () => {
    for (const ok of ['9876543210', '+91 98765-43210', '09876543210', '919876543210']) {
      expect(indianMobile(ok)).toBe('9876543210')
    }
    for (const bad of ['', '98765', '1234567890', 'Ravi']) expect(indianMobile(bad)).toBeNull()
  })

  test('text the PDF font cannot draw', () => {
    expect(isPrintable('Ravi – “½ tablet”\nafter food')).toBe(true)
    expect(isPrintable('रवि')).toBe(false)
  })
})

describe('admin forms', () => {
  test('empty fields become null', () => {
    const form = new FormData()
    form.set('name', ' City Clinic ')
    form.set('phone', '  ')
    expect(texts(form)).toEqual({ name: 'City Clinic', phone: null })
  })

  test('suggested passwords fit the rules and differ', () => {
    expect(suggestPassword()).toMatch(/^[a-z2-9]{4}(-[a-z2-9]{4}){2}$/)
    expect(suggestPassword()).not.toBe(suggestPassword())
  })
})

describe('visit form', () => {
  beforeAll(() => { vi.useFakeTimers({ now: new Date(`${DAY}T10:00`) }) })
  afterAll(() => { vi.useRealTimers() })

  test('blank medicine rows are ignored, half-filled ones are errors', () => {
    expect(validateVisit(visit({}))).toEqual({})
    expect(toRequest(visit({})).prescription).toBeNull()
    const half = { ...emptyItem(), dosage: '1 tablet' }
    expect(Object.keys(validateVisit(visit({ items: [half] })))).toEqual([
      `item-${half.key}-medicine`,
      `item-${half.key}-frequency`,
      `item-${half.key}-days`,
    ])
  })

  test('an empty visit cannot be saved', () => {
    expect(validateVisit(visit({ chiefComplaint: ' ' }))).toHaveProperty('chiefComplaint')
  })

  test('limits and formats', () => {
    const errors = validateVisit(visit({ bp: '120', tempF: '38', pulse: '7.5', followUpDate: '2026-12-23' }))
    expect(Object.keys(errors).sort()).toEqual(['bp', 'followUpDate', 'pulse', 'tempF'])
    expect(validateVisit(visit({ followUpDate: '2026-12-23' }), '2026-12-23')).toEqual({})
    for (const days of ['', '0', '2.5', '366', 'x']) {
      expect(Object.keys(validateVisit(visit({ items: [item({ days })] })))).toHaveLength(1)
    }
    for (const frequency of ['sos', '½-0-½', '1-1-1-1']) {
      expect(validateVisit(visit({ items: [item({ frequency })] }))).toEqual({})
    }
  })

  test('the request sends an id or free text, never both', () => {
    const request = toRequest(
      visit({
        diagnoses: [{ id: 7, text: 'Dengue fever' }, { id: null, text: ' Viral? ' }],
        items: [item({}), item({ medicine: { id: null, text: 'Home mix' }, frequency: 'sos' })],
      }),
    )
    expect(request.diagnoses).toEqual([
      { diseaseId: 7, freeText: null, primary: true },
      { diseaseId: null, freeText: 'Viral?', primary: false },
    ])
    expect(request.prescription?.items).toMatchObject([
      { medicineId: 1, medicineName: null, durationDays: 5 },
      { medicineId: null, medicineName: 'Home mix', frequency: 'SOS' },
    ])
    expect(request.vitals).toBeNull()
  })
})
