import { BellRing, Building2, Save } from 'lucide-react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, errorMessage } from '../api/client'
import type { Clinic, ClinicSettings } from '../api/types'
import { ClinicFields, readClinic } from '../components/adminFields'
import { CheckedField } from '../components/CheckedField'
import { Alert, Field, PageHead, QueryState } from '../components/ui'
import { formatHour } from '../lib/format'
import { rules } from '../lib/rules'

export function ClinicPage() {
  const clinic = useQuery({ queryKey: ['clinic'], queryFn: () => api.get<Clinic>('/clinic') })
  const settings = useQuery({ queryKey: ['clinic-settings'], queryFn: () => api.get<ClinicSettings>('/clinic/settings') })
  return (
    <>
      <PageHead title="Clinic"><p className="muted">Details and settings of your clinic.</p></PageHead>
      {clinic.data ? <Profile clinic={clinic.data} /> : <QueryState query={clinic} />}
      {settings.data ? <Settings settings={settings.data} /> : <QueryState query={settings} />}
    </>
  )
}

function Profile({ clinic }: { clinic: Clinic }) {
  const queryClient = useQueryClient()
  const save = useMutation({
    mutationFn: (form: FormData) => api.put<Clinic>('/clinic', readClinic(form, clinic.timezone)),
    onSuccess: (updated) => queryClient.setQueryData(['clinic'], updated),
  })
  return (
    <form className="card" onChange={() => save.reset()} onSubmit={(e) => { e.preventDefault(); save.mutate(new FormData(e.currentTarget)) }}>
      <h2><Building2 />Clinic details</h2>
      <p className="muted">Printed at the top of every new prescription.</p>
      <ClinicFields clinic={clinic} />
      {save.error && <Alert>{errorMessage(save.error)}</Alert>}
      {save.isSuccess && <Alert kind="success">Clinic details saved.</Alert>}
      <button type="submit" disabled={save.isPending}><Save />Save details</button>
    </form>
  )
}

const HOURS = Array.from({ length: 24 }, (_, hour) => <option key={hour} value={hour}>{formatHour(hour)}</option>)

function Settings({ settings: s }: { settings: ClinicSettings }) {
  const queryClient = useQueryClient()
  const save = useMutation({
    mutationFn: (form: FormData) => {
      const number = (name: string) => Number(form.get(name))
      return api.put<ClinicSettings>('/clinic/settings', {
        ...s, // SMS, language and the channel are kept as they are: only email in English works so far
        reminderDaysBefore: number('reminderDaysBefore'),
        reminderSendHour: number('reminderSendHour'),
        quietHoursStart: number('quietHoursStart'),
        quietHoursEnd: number('quietHoursEnd'),
        skipPastReminders: !form.has('sendLateReminders'),
        messagesEnabled: form.has('messagesEnabled'),
        includeDiagnosis: form.has('includeDiagnosis'),
      } satisfies ClinicSettings)
    },
    onSuccess: (updated) => queryClient.setQueryData(['clinic-settings'], updated),
  })
  return (
    <form className="card" onChange={() => save.reset()} onSubmit={(e) => { e.preventDefault(); save.mutate(new FormData(e.currentTarget)) }}>
      <h2><BellRing />Messages and reminders</h2>
      <label className="check">
        <input type="checkbox" name="messagesEnabled" defaultChecked={s.messagesEnabled} />
        <span>Send prescriptions and reminders {s.patientChannel === 'EMAIL' ? 'by email' : 'on WhatsApp'} <span className="muted">(only to patients who agreed)</span></span>
      </label>
      <label className="check">
        <input type="checkbox" name="includeDiagnosis" defaultChecked={s.includeDiagnosis} />
        <span>Print the diagnosis on prescriptions <span className="muted">(anyone who opens the message or holds the paper can read it)</span></span>
      </label>
      <div className="grid">
        <CheckedField label="Remind this many days before" rule={rules.number(0, 30)} name="reminderDaysBefore" required defaultValue={s.reminderDaysBefore} />
        <Field label="Send reminders at">{(p) => <select {...p} name="reminderSendHour" defaultValue={s.reminderSendHour}>{HOURS}</select>}</Field>
        <Field label="No reminders from" hint="Same hour in both: no quiet time">{(p) => <select {...p} name="quietHoursStart" defaultValue={s.quietHoursStart}>{HOURS}</select>}</Field>
        <Field label="No reminders until">{(p) => <select {...p} name="quietHoursEnd" defaultValue={s.quietHoursEnd}>{HOURS}</select>}</Field>
      </div>
      <label className="check">
        <input type="checkbox" name="sendLateReminders" defaultChecked={!s.skipPastReminders} />
        <span>For short courses, remind the next day if the usual reminder day has already passed</span>
      </label>
      <p className="hint">Reminders that are already planned keep their time.</p>
      {save.error && <Alert>{errorMessage(save.error)}</Alert>}
      {save.isSuccess && <Alert kind="success">Settings saved.</Alert>}
      <button type="submit" disabled={save.isPending}><Save />Save settings</button>
    </form>
  )
}
