import type { ItemInput, Timing, Visit, VisitDetails, VisitType } from '../api/types'
import { isPrintable, NOT_PRINTABLE } from './format'

/** A master list entry (id set) or free text. */
export interface Choice {
  id: number | null
  text: string
}

export interface ItemForm {
  key: number
  medicine: Choice
  dosage: string
  frequency: string
  timing: Timing | ''
  days: string
  quantity: string
  instructions: string
}

export interface VisitForm {
  visitType: VisitType
  chiefComplaint: string
  symptoms: string
  bp: string
  pulse: string
  tempF: string
  weightKg: string
  spo2: string
  diagnoses: Choice[]
  items: ItemForm[]
  advice: string
  clinicalNotes: string
  followUpDate: string
}

export const FREQUENCIES = ['1-0-1', '1-1-1', '1-0-0', '0-0-1', '0-1-0', '1-1-1-1', '½-0-½', 'SOS', 'STAT', 'WEEKLY']
const FREQUENCY = /^([0-9½¼./]+(-[0-9½¼./]+){1,3}|SOS|OD|BD|TDS|QID|HS|STAT|WEEKLY)$/

let nextKey = 1
export const emptyItem = (): ItemForm => ({
  key: nextKey++,
  medicine: { id: null, text: '' },
  dosage: '',
  frequency: '',
  timing: '',
  days: '',
  quantity: '',
  instructions: '',
})

export const emptyVisit = (visitType: VisitType): VisitForm => ({
  visitType,
  chiefComplaint: '',
  symptoms: '',
  bp: '',
  pulse: '',
  tempF: '',
  weightKg: '',
  spo2: '',
  diagnoses: [],
  items: [emptyItem()],
  advice: '',
  clinicalNotes: '',
  followUpDate: '',
})

const text = (v: string | number | null | undefined) => (v == null ? '' : String(v))

export function fromVisit(v: Visit): VisitForm {
  return {
    visitType: v.visitType,
    chiefComplaint: text(v.chiefComplaint),
    symptoms: text(v.symptoms),
    bp: text(v.vitals?.bp),
    pulse: text(v.vitals?.pulse),
    tempF: text(v.vitals?.tempF),
    weightKg: text(v.vitals?.weightKg),
    spo2: text(v.vitals?.spo2),
    diagnoses: v.diagnoses.map((d) => ({ id: d.diseaseId, text: d.name })),
    items: v.prescription
      ? v.prescription.items.map((i) => ({
          key: nextKey++,
          medicine: { id: i.medicineId, text: i.medicineName },
          dosage: text(i.dosage),
          frequency: i.frequency,
          timing: i.timing ?? '',
          days: text(i.durationDays),
          quantity: text(i.quantity),
          instructions: text(i.instructions),
        }))
      : [emptyItem()],
    advice: text(v.advice),
    clinicalNotes: text(v.clinicalNotes),
    followUpDate: text(v.followUpDate),
  }
}

/** An untouched row is ignored; a half-filled one is an error, never silently dropped. */
export const isBlankItem = (i: ItemForm) =>
  !(i.medicine.text + i.dosage + i.frequency + i.timing + i.days + i.quantity + i.instructions).trim()

/** Keys are field names, or "item-<key>-<field>". The limits match the server's. */
export function validateVisit(f: VisitForm, today: string, savedFollowUp = ''): Record<string, string> {
  const errors: Record<string, string> = {}
  const range = (field: 'pulse' | 'tempF' | 'weightKg' | 'spo2', min: number, max: number, whole = false) => {
    const value = f[field].trim()
    if (!value) return
    const n = Number(value)
    if (!(n >= min && n <= max) || (whole && !Number.isInteger(n))) errors[field] = `Must be ${min} to ${max}`
  }
  if (f.bp.trim() && !/^\d{2,3}\/\d{2,3}$/.test(f.bp.trim())) errors.bp = 'Write it like 120/80'
  range('pulse', 0, 400, true)
  range('tempF', 70, 115)
  range('weightKg', 0.2, 500)
  range('spo2', 0, 100, true)
  for (const field of ['chiefComplaint', 'advice'] as const) {
    if (!isPrintable(f[field])) errors[field] = NOT_PRINTABLE
  }
  if (f.diagnoses.some((d) => !isPrintable(d.text))) errors.diagnoses = NOT_PRINTABLE
  if (f.followUpDate && f.followUpDate !== savedFollowUp && f.followUpDate < today) {
    errors.followUpDate = 'Cannot be in the past'
  }

  for (const i of f.items.filter((item) => !isBlankItem(item))) {
    const fail = (field: string, message: string) => (errors[`item-${i.key}-${field}`] = message)
    const days = Number(i.days)
    const quantity = Number(i.quantity)
    if (!i.medicine.text.trim()) fail('medicine', 'Choose or type a medicine')
    else if (!isPrintable(i.medicine.text)) fail('medicine', NOT_PRINTABLE)
    if (!isPrintable(i.dosage)) fail('dosage', NOT_PRINTABLE)
    if (!isPrintable(i.instructions)) fail('instructions', NOT_PRINTABLE)
    if (!FREQUENCY.test(i.frequency.trim().toUpperCase())) fail('frequency', 'Like 1-0-1 or SOS')
    if (!i.days.trim() || !Number.isInteger(days) || days < 1 || days > 365) fail('days', '1 to 365')
    if (i.quantity.trim() && (!Number.isInteger(quantity) || quantity < 1 || quantity > 10000)) fail('quantity', '1 to 10000')
  }
  if (!f.chiefComplaint.trim() && !f.diagnoses.length && f.items.every(isBlankItem)) {
    errors.chiefComplaint = 'Add a complaint, a diagnosis or a medicine'
  }
  return errors
}

const orNull = (s: string) => s.trim() || null
const numberOrNull = (s: string) => (s.trim() ? Number(s) : null)

export function toRequest(f: VisitForm): VisitDetails {
  const vitals = {
    bp: orNull(f.bp),
    pulse: numberOrNull(f.pulse),
    tempF: numberOrNull(f.tempF),
    weightKg: numberOrNull(f.weightKg),
    spo2: numberOrNull(f.spo2),
  }
  const items = f.items
    .filter((i) => !isBlankItem(i))
    .map(
      (i): ItemInput => ({
        medicineId: i.medicine.id,
        medicineName: i.medicine.id === null ? i.medicine.text.trim() : null,
        dosage: orNull(i.dosage),
        frequency: i.frequency.trim().toUpperCase(),
        timing: i.timing || null,
        durationDays: Number(i.days),
        quantity: numberOrNull(i.quantity),
        instructions: orNull(i.instructions),
      }),
    )
  return {
    visitType: f.visitType,
    chiefComplaint: orNull(f.chiefComplaint),
    symptoms: orNull(f.symptoms),
    vitals: Object.values(vitals).some((v) => v !== null) ? vitals : null,
    clinicalNotes: orNull(f.clinicalNotes),
    advice: orNull(f.advice),
    followUpDate: f.followUpDate || null,
    diagnoses: f.diagnoses.map((d, index) => ({
      diseaseId: d.id,
      freeText: d.id === null ? d.text.trim() : null,
      primary: index === 0,
    })),
    prescription: items.length ? { items } : null,
  }
}
