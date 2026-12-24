import type { ItemInput, Timing, Visit, VisitDetails, VisitType } from '../api/types'
import { isPrintable, NOT_PRINTABLE } from './format'
import { problem, rules } from './rules'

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

const PRINTED = rules.printable(5000)

/** An untouched row is ignored; a half-filled one is an error, never silently dropped. */
export const isBlankItem = (i: ItemForm) =>
  !(i.medicine.text + i.dosage + i.frequency + i.timing + i.days + i.quantity + i.instructions).trim()

/** Keys are field names, or "item-<key>-<field>". The limits match the server's. */
export function validateVisit(f: VisitForm, savedFollowUp = ''): Record<string, string> {
  const errors: Record<string, string> = {}
  const add = (key: string, error: string | undefined) => { if (error) errors[key] = error }
  add('bp', problem(rules.bloodPressure, f.bp))
  for (const field of ['pulse', 'tempF', 'weightKg', 'spo2'] as const) add(field, problem(rules[field], f[field]))
  for (const field of ['chiefComplaint', 'advice'] as const) add(field, problem(PRINTED, f[field]))
  if (f.diagnoses.some((d) => !isPrintable(d.text))) errors.diagnoses = NOT_PRINTABLE
  add('followUpDate', problem(rules.followUp(savedFollowUp), f.followUpDate))

  for (const i of f.items.filter((item) => !isBlankItem(item))) {
    const key = (field: string) => `item-${i.key}-${field}`
    add(key('medicine'), i.medicine.text.trim() ? problem(PRINTED, i.medicine.text) : 'Choose or type a medicine')
    add(key('dosage'), problem(PRINTED, i.dosage))
    add(key('instructions'), problem(PRINTED, i.instructions))
    add(key('frequency'), i.frequency.trim() ? problem(rules.frequency, i.frequency) : 'Like 1-0-1 or SOS')
    add(key('days'), i.days.trim() ? problem(rules.days, i.days) : 'Must be 1 to 365')
    add(key('quantity'), problem(rules.quantity, i.quantity))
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
