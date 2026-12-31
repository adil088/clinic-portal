import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useBlocker } from 'react-router'
import { api, errorMessage } from '../api/client'
import type { Disease, Medicine, Timing, VisitDetails, VisitType } from '../api/types'
import { formatDay, isPrintable, NOT_PRINTABLE, timingLabel, today, visitTypeLabel } from '../lib/format'
import { latestFollowUp, rules, type Rule } from '../lib/rules'
import { emptyItem, FREQUENCIES, toRequest, validateVisit, type Choice, type ItemForm, type VisitForm } from '../lib/visitForm'
import { CheckedField } from './CheckedField'
import { Combobox } from './Combobox'
import { BloodPressure, Breath, Calendar, Clipboard, Pill, Plus, Prescription, Pulse, Save, Spinner, Stethoscope, Thermometer, Trash, Warning, Weight, X, type Icon } from './icons'
import { Alert, Field } from './ui'

const searchMedicines = async (q: string) =>
  (await api.get<Medicine[]>(`/medicines/search?q=${encodeURIComponent(q)}`)).map((m) => ({
    id: m.id,
    text: m.strength ? `${m.brandName} (${m.strength})` : m.brandName,
    detail: [m.genericName, m.form?.toLowerCase()].filter(Boolean).join(', '),
  }))

const searchDiseases = async (q: string) =>
  (await api.get<Disease[]>(`/diseases/search?q=${encodeURIComponent(q)}`)).map((d) => ({
    id: d.id,
    text: d.name,
    detail: d.icd10Code ?? undefined,
  }))

export function VisitFormView({ initial, submitLabel, onSave }: {
  initial: VisitForm
  submitLabel: string
  /** Must resolve only once the visit is stored; navigation happens in `done`. */
  onSave: (request: VisitDetails) => Promise<() => void>
}) {
  const [form, setForm] = useState(initial)
  const [diagnosis, setDiagnosis] = useState<Choice>({ id: null, text: '' })
  const [attempted, setAttempted] = useState(false)
  const [failure, setFailure] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const formRef = useRef<HTMLFormElement>(null)
  const saved = useRef(false)

  // text still in the diagnosis box counts: the doctor sees it and expects it to be saved
  const complete = diagnosis.text.trim()
    ? { ...form, diagnoses: [...form.diagnoses, { id: diagnosis.id, text: diagnosis.text.trim() }] } : form
  // shown from the first attempt to save, and gone as soon as a field is corrected
  const errors = attempted ? validateVisit(complete, initial.followUpDate) : {}

  const dirty = form !== initial || diagnosis.text !== ''
  const blocker = useBlocker(({ currentLocation, nextLocation }) =>
    dirty && !saved.current && currentLocation.pathname !== nextLocation.pathname && !nextLocation.pathname.startsWith('/login'))
  useEffect(() => {
    if (!dirty) return
    const warn = (e: BeforeUnloadEvent) => {
      if (!saved.current) e.preventDefault()
    }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])

  const set = <K extends keyof VisitForm>(key: K, value: VisitForm[K]) => setForm((f) => ({ ...f, [key]: value }))
  const setItem = (key: number, change: Partial<ItemForm>) =>
    setForm((f) => ({ ...f, items: f.items.map((i) => (i.key === key ? { ...i, ...change } : i)) }))
  const addDiagnosis = (choice: Choice) => {
    const label = choice.text.trim()
    setForm((f) => f.diagnoses.some((d) => d.text.toLowerCase() === label.toLowerCase())
      ? f : { ...f, diagnoses: [...f.diagnoses, { id: choice.id, text: label }] })
    setDiagnosis({ id: null, text: '' })
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (saving) return
    setAttempted(true)
    setFailure(null)
    if (Object.keys(validateVisit(complete, initial.followUpDate)).length) {
      requestAnimationFrame(() => formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus())
      return
    }
    setSaving(true)
    try {
      const done = await onSave(toRequest(complete))
      saved.current = true
      done()
    } catch (error) {
      setFailure(errorMessage(error))
      setSaving(false)
    }
  }

  const vital = (key: 'bp' | 'pulse' | 'tempF' | 'weightKg' | 'spo2', label: string, icon: Icon, placeholder?: string) => (
    <CheckedField label={label} icon={icon} error={errors[key]} rule={key === 'bp' ? rules.bloodPressure : rules[key]} placeholder={placeholder}
      value={form[key]} onChange={(value) => set(key, value)} />
  )
  const area = (key: 'chiefComplaint' | 'symptoms' | 'advice' | 'clinicalNotes', label: string, rows: number, rule: Rule, hint?: string) => (
    <CheckedField label={label} error={errors[key]} hint={hint} rule={rule} rows={rows} value={form[key]} onChange={(value) => set(key, value)} />
  )
  const unprintable = (text: string) => (isPrintable(text) ? undefined : NOT_PRINTABLE)

  return (
    <form ref={formRef} onSubmit={submit} noValidate>
      <section className="card">
        <h2><Stethoscope />Complaint and findings</h2>
        <Field label="Visit type">
          {(p) => (
            <select {...p} className="narrow" value={form.visitType} onChange={(e) => set('visitType', e.target.value as VisitType)}>
              {Object.entries(visitTypeLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          )}
        </Field>
        {area('chiefComplaint', 'Complaint', 2, rules.printable(5000))}
        {area('symptoms', 'Symptoms and findings', 2, rules.anyText(5000))}
        <div className="vitals">
          {vital('bp', 'BP (mmHg)', BloodPressure, '120/80')}
          {vital('pulse', 'Pulse (/min)', Pulse)}
          {vital('tempF', 'Temp (°F)', Thermometer)}
          {vital('weightKg', 'Weight (kg)', Weight)}
          {vital('spo2', 'SpO₂ (%)', Breath)}
        </div>
      </section>

      <section className="card">
        <h2><Clipboard />Diagnosis</h2>
        {form.diagnoses.length > 0 && (
          <ul className="chips">
            {form.diagnoses.map((d, i) => (
              <li key={d.text}>
                {d.text}{i === 0 && form.diagnoses.length > 1 && <span className="muted"> main</span>}
                <button type="button" aria-label={`Remove ${d.text}`} onClick={() => set('diagnoses', form.diagnoses.filter((x) => x !== d))}><X /></button>
              </li>
            ))}
          </ul>
        )}
        <Field label="Add a diagnosis" error={unprintable(diagnosis.text) ?? errors.diagnoses} hint="Pick from the list, or type your own and press Enter">
          {(p) => <Combobox field={p} value={diagnosis} queryKey="diseases" search={searchDiseases} onChange={setDiagnosis} onCommit={addDiagnosis} placeholder="Name or ICD-10 code" />}
        </Field>
      </section>

      <section className="card">
        <h2><Prescription />Prescription</h2>
        {form.items.map((item, index) => {
          const error = (field: string) => errors[`item-${item.key}-${field}`]
          return (
            <fieldset key={item.key} className="medicine">
              <legend><Pill />Medicine {index + 1}</legend>
              <Field label="Medicine" className="wide" error={unprintable(item.medicine.text) ?? error('medicine')}>
                {(p) => <Combobox field={p} value={item.medicine} queryKey="medicines" search={searchMedicines} onChange={(medicine) => setItem(item.key, { medicine })} placeholder="Brand or generic name" />}
              </Field>
              <CheckedField label="Dose" placeholder="1 tablet" error={error('dosage')} rule={rules.printable(50)}
                value={item.dosage} onChange={(dosage) => setItem(item.key, { dosage })} />
              <CheckedField label="Frequency" list="frequencies" placeholder="1-0-1" error={error('frequency')} rule={rules.frequency}
                value={item.frequency} onChange={(frequency) => setItem(item.key, { frequency })} />
              <Field label="When">
                {(p) => (
                  <select {...p} value={item.timing} onChange={(e) => setItem(item.key, { timing: e.target.value as Timing | '' })}>
                    <option value="">Any time</option>
                    {Object.entries(timingLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                  </select>
                )}
              </Field>
              <CheckedField label="Days" error={error('days')} rule={rules.days}
                value={item.days} onChange={(days) => setItem(item.key, { days })} />
              <CheckedField label="Quantity" error={error('quantity')} rule={rules.quantity}
                value={item.quantity} onChange={(quantity) => setItem(item.key, { quantity })} />
              <CheckedField label="Instructions" className="wide" error={error('instructions')} rule={rules.printable(300)}
                value={item.instructions} onChange={(instructions) => setItem(item.key, { instructions })} />
              <button type="button" className="link remove" aria-label={`Remove medicine ${index + 1}`} onClick={() => set('items', form.items.filter((i) => i.key !== item.key))}><Trash />Remove</button>
            </fieldset>
          )
        })}
        <datalist id="frequencies">{FREQUENCIES.map((f) => <option key={f} value={f} />)}</datalist>
        <button type="button" className="secondary" disabled={form.items.length >= 30} onClick={() => set('items', [...form.items, emptyItem()])}><Plus />Add medicine</button>
      </section>

      <section className="card">
        <h2><Calendar />Advice and follow-up</h2>
        {area('advice', 'Advice for the patient', 2, rules.printable(5000), 'Printed on the prescription')}
        {area('clinicalNotes', 'Private notes', 3, rules.anyText(20_000), 'Only for doctors of this clinic; never printed or sent')}
        <CheckedField label="Follow-up date" error={errors.followUpDate} rule={rules.followUp(initial.followUpDate)}
          hint={form.followUpDate ? formatDay(form.followUpDate) : 'Leave empty to use the end of the medicine course'}
          type="date" inputClass="narrow" min={today()} max={latestFollowUp()} value={form.followUpDate} onChange={(value) => set('followUpDate', value)} />
      </section>

      {failure && <Alert>{failure}</Alert>}
      {Object.keys(errors).length > 0 && <Alert>Some fields need attention. They are marked above.</Alert>}
      <div className="actions save-bar"><button type="submit" disabled={saving}>{saving ? <Spinner className="spin" /> : <Save />}{saving ? 'Saving…' : submitLabel}</button></div>

      {blocker.state === 'blocked' && (
        <div className="overlay">
          <div role="alertdialog" aria-modal="true" aria-labelledby="leave-title" className="card dialog">
            <h2 id="leave-title"><Warning />Leave without saving?</h2>
            <p>What you entered for this visit will be lost.</p>
            <div className="actions">
              <button type="button" autoFocus onClick={() => blocker.reset()}>Keep writing</button>
              <button type="button" className="secondary" onClick={() => blocker.proceed()}>Leave</button>
            </div>
          </div>
        </div>
      )}
    </form>
  )
}
