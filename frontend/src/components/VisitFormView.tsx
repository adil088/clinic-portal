import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useBlocker } from 'react-router'
import { api, errorMessage } from '../api/client'
import type { Disease, Medicine, Timing, VisitDetails, VisitType } from '../api/types'
import { formatDay, timingLabel, today, visitTypeLabel } from '../lib/format'
import { emptyItem, FREQUENCIES, toRequest, validateVisit, type Choice, type ItemForm, type VisitForm } from '../lib/visitForm'
import { Combobox } from './Combobox'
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
  const errors = attempted ? validateVisit(complete, today(), initial.followUpDate) : {}

  const dirty = form !== initial || diagnosis.text !== ''
  const blocker = useBlocker(({ currentLocation, nextLocation }) =>
    dirty && !saved.current && currentLocation.pathname !== nextLocation.pathname && nextLocation.pathname !== '/login')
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
    if (Object.keys(validateVisit(complete, today(), initial.followUpDate)).length) {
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

  const input = (key: 'bp' | 'pulse' | 'tempF' | 'weightKg' | 'spo2', label: string, placeholder?: string) => (
    <Field label={label} error={errors[key]}>
      {(p) => <input {...p} inputMode={key === 'bp' ? 'text' : 'decimal'} placeholder={placeholder} value={form[key]} onChange={(e) => set(key, e.target.value)} />}
    </Field>
  )
  const area = (key: 'chiefComplaint' | 'symptoms' | 'advice' | 'clinicalNotes', label: string, rows: number, hint?: string) => (
    <Field label={label} error={errors[key]} hint={hint}>
      {(p) => <textarea {...p} rows={rows} maxLength={key === 'clinicalNotes' ? 20000 : 5000} value={form[key]} onChange={(e) => set(key, e.target.value)} />}
    </Field>
  )

  return (
    <form ref={formRef} onSubmit={submit} noValidate>
      <section className="card">
        <Field label="Visit type">
          {(p) => (
            <select {...p} className="narrow" value={form.visitType} onChange={(e) => set('visitType', e.target.value as VisitType)}>
              {Object.entries(visitTypeLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          )}
        </Field>
        {area('chiefComplaint', 'Complaint', 2)}
        {area('symptoms', 'Symptoms and findings', 2)}
        <div className="vitals">
          {input('bp', 'BP (mmHg)', '120/80')}
          {input('pulse', 'Pulse (/min)')}
          {input('tempF', 'Temp (°F)')}
          {input('weightKg', 'Weight (kg)')}
          {input('spo2', 'SpO₂ (%)')}
        </div>
      </section>

      <section className="card">
        <h2>Diagnosis</h2>
        {form.diagnoses.length > 0 && (
          <ul className="chips">
            {form.diagnoses.map((d, i) => (
              <li key={d.text}>
                {d.text}{i === 0 && form.diagnoses.length > 1 && <span className="muted"> main</span>}
                <button type="button" aria-label={`Remove ${d.text}`} onClick={() => set('diagnoses', form.diagnoses.filter((x) => x !== d))}>×</button>
              </li>
            ))}
          </ul>
        )}
        <Field label="Add a diagnosis" error={errors.diagnoses} hint="Pick from the list, or type your own and press Enter">
          {(p) => <Combobox field={p} value={diagnosis} queryKey="diseases" search={searchDiseases} onChange={setDiagnosis} onCommit={addDiagnosis} placeholder="Name or ICD-10 code" />}
        </Field>
      </section>

      <section className="card">
        <h2>Prescription</h2>
        {form.items.map((item, index) => {
          const error = (field: string) => errors[`item-${item.key}-${field}`]
          return (
            <fieldset key={item.key} className="medicine">
              <legend>Medicine {index + 1}</legend>
              <Field label="Medicine" className="wide" error={error('medicine')}>
                {(p) => <Combobox field={p} value={item.medicine} queryKey="medicines" search={searchMedicines} onChange={(medicine) => setItem(item.key, { medicine })} placeholder="Brand or generic name" />}
              </Field>
              <Field label="Dose" error={error('dosage')}>
                {(p) => <input {...p} maxLength={50} placeholder="1 tablet" value={item.dosage} onChange={(e) => setItem(item.key, { dosage: e.target.value })} />}
              </Field>
              <Field label="Frequency" error={error('frequency')}>
                {(p) => <input {...p} list="frequencies" maxLength={20} placeholder="1-0-1" value={item.frequency} onChange={(e) => setItem(item.key, { frequency: e.target.value })} />}
              </Field>
              <Field label="When">
                {(p) => (
                  <select {...p} value={item.timing} onChange={(e) => setItem(item.key, { timing: e.target.value as Timing | '' })}>
                    <option value="">Any time</option>
                    {Object.entries(timingLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                  </select>
                )}
              </Field>
              <Field label="Days" error={error('days')}>
                {(p) => <input {...p} inputMode="numeric" value={item.days} onChange={(e) => setItem(item.key, { days: e.target.value })} />}
              </Field>
              <Field label="Quantity" error={error('quantity')}>
                {(p) => <input {...p} inputMode="numeric" value={item.quantity} onChange={(e) => setItem(item.key, { quantity: e.target.value })} />}
              </Field>
              <Field label="Instructions" className="wide" error={error('instructions')}>
                {(p) => <input {...p} maxLength={300} value={item.instructions} onChange={(e) => setItem(item.key, { instructions: e.target.value })} />}
              </Field>
              <button type="button" className="link remove" aria-label={`Remove medicine ${index + 1}`} onClick={() => set('items', form.items.filter((i) => i.key !== item.key))}>Remove</button>
            </fieldset>
          )
        })}
        <datalist id="frequencies">{FREQUENCIES.map((f) => <option key={f} value={f} />)}</datalist>
        <button type="button" className="secondary" disabled={form.items.length >= 30} onClick={() => set('items', [...form.items, emptyItem()])}>Add medicine</button>
      </section>

      <section className="card">
        {area('advice', 'Advice for the patient', 2, 'Printed on the prescription')}
        {area('clinicalNotes', 'Private notes', 3, 'Only for doctors of this clinic; never printed or sent')}
        <Field label="Follow-up date" error={errors.followUpDate} hint={form.followUpDate ? formatDay(form.followUpDate) : 'Leave empty to use the end of the medicine course'}>
          {(p) => <input {...p} type="date" className="narrow" min={today()} value={form.followUpDate} onChange={(e) => set('followUpDate', e.target.value)} />}
        </Field>
      </section>

      {failure && <Alert>{failure}</Alert>}
      {Object.keys(errors).length > 0 && <Alert>Some fields need attention. They are marked above.</Alert>}
      <div className="actions"><button type="submit" disabled={saving}>{saving ? 'Saving…' : submitLabel}</button></div>

      {blocker.state === 'blocked' && (
        <div className="overlay">
          <div role="alertdialog" aria-modal="true" aria-labelledby="leave-title" className="card dialog">
            <h2 id="leave-title">Leave without saving?</h2>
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
