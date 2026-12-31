import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { api, errorMessage } from '../api/client'
import { useSession } from '../api/session'
import type { Page, Reminder, ReminderStatus } from '../api/types'
import { Bell, BellSlash, Calendar } from '../components/icons'
import { Alert, Avatar, Empty, Field, PageHead, Pager, QueryState } from '../components/ui'
import { usePatientChannel } from '../lib/channel'
import { formatDateTime, formatDay, toLocalInput } from '../lib/format'

/** In the order of the menu. */
const VIEWS: Record<Exclude<ReminderStatus, 'QUEUED'>, { label: string; empty: string }> = {
  PENDING: { label: 'Upcoming', empty: 'No upcoming reminders' },
  RESCHEDULE_REQUESTED: { label: 'Wants another date', empty: 'No patient is waiting for another date' },
  CONFIRMED: { label: 'Confirmed by patient', empty: 'No confirmed reminders' },
  SENT: { label: 'Sent, no answer yet', empty: 'No sent reminders' },
  FAILED: { label: 'Not delivered', empty: 'No failed reminders' },
  CANCELLED: { label: 'Cancelled', empty: 'No cancelled reminders' },
}
type View = keyof typeof VIEWS
/** Patients can answer on WhatsApp only. */
const ANSWERS = ['RESCHEDULE_REQUESTED', 'CONFIRMED']

const REASONS: Record<string, string> = {
  PATIENT_RETURNED: 'The patient came back earlier',
  VISIT_EDITED: 'Replaced after the visit was edited',
  VISIT_CANCELLED: 'The visit was cancelled',
  CANCELLED_BY_DOCTOR: 'Cancelled by the doctor',
  NO_CONSENT: 'Not sent: the patient has not agreed to messages',
  NO_ADDRESS: 'Not sent: no email address is recorded',
  CHANNEL_DISABLED: 'Not sent: messages are turned off for this clinic',
  CLINIC_SUSPENDED: 'The clinic account is suspended',
}

const list = (status: View, page: number, from = '', to = '') => {
  const params = new URLSearchParams({ status, page: String(page), newestFirst: String(status !== 'PENDING') })
  if (from) params.set('from', from)
  if (to) params.set('to', to)
  return api.get<Page<Reminder>>(`/reminders?${params}`)
}

export function RemindersPage() {
  const session = useSession()
  const isDoctor = session.status === 'signedIn' && session.user.role === 'DOCTOR'
  const { by, isEmail } = usePatientChannel()
  const [view, setView] = useState<View>('PENDING')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [page, setPage] = useState(0)
  const badRange = !!from && !!to && to < from

  const query = useQuery({
    queryKey: ['reminders', view, from, to, page],
    queryFn: () => list(view, page, from, to),
    enabled: !badRange,
  })
  const waiting = useQuery({ queryKey: ['reminders', 'waiting'], queryFn: () => list('RESCHEDULE_REQUESTED', 0), refetchInterval: 60_000 })
  const count = waiting.data?.totalElements ?? 0
  const show = (next: View) => {
    setView(next)
    setPage(0)
  }

  return (
    <>
      <PageHead title="Reminders"><p className="muted">Follow-up messages that go to patients {by}.</p></PageHead>
      {count > 0 && view !== 'RESCHEDULE_REQUESTED' && (
        <Alert kind="warning">
          <button type="button" className="link" onClick={() => {
            setFrom('')
            setTo('')
            show('RESCHEDULE_REQUESTED')
          }}>{count} {count === 1 ? 'patient' : 'patients'} asked for another date</button>
        </Alert>
      )}
      <div className="filters">
        <Field label="Show" className="wide">
          {(p) => (
            <select {...p} value={view} onChange={(e) => show(e.target.value as View)}>
              {Object.entries(VIEWS).filter(([value]) => !isEmail || value === view || !ANSWERS.includes(value))
                .map(([value, { label }]) => <option key={value} value={value}>{isEmail && value === 'SENT' ? 'Sent' : label}</option>)}
            </select>
          )}
        </Field>
        <Field label="From">
          {(p) => <input {...p} type="date" value={from} onChange={(e) => { setFrom(e.target.value); setPage(0) }} />}
        </Field>
        <Field label="To" error={badRange ? 'Must not be before From' : undefined}>
          {(p) => <input {...p} type="date" value={to} onChange={(e) => { setTo(e.target.value); setPage(0) }} />}
        </Field>
      </div>
      {!badRange && <QueryState query={query} />}
      {!badRange && query.data && (query.data.items.length === 0
        ? <Empty icon={Bell}>{VIEWS[view].empty}{(from || to) && ' in this period'}.</Empty>
        : <ul className="list">{query.data.items.map((r) => <ReminderRow key={r.id} reminder={r} isDoctor={isDoctor} />)}</ul>)}
      {!badRange && query.data && <Pager page={page} totalPages={query.data.totalPages} onChange={setPage} />}
    </>
  )
}

function timeProblem(time: string) {
  const at = new Date(time).getTime()
  if (!(at > Date.now())) return 'Choose a time in the future'
  return at > Date.now() + 730 * 24 * 3600_000 ? 'Must be within two years' : undefined
}

function ReminderRow({ reminder: r, isDoctor }: { reminder: Reminder; isDoctor: boolean }) {
  const queryClient = useQueryClient()
  const [mode, setMode] = useState<'view' | 'time' | 'cancel'>('view')
  const [time, setTime] = useState('')
  const [timeError, setTimeError] = useState<string>()
  const change = useMutation({
    mutationFn: (body: { action: 'RESCHEDULE'; scheduledAt: string } | { action: 'CANCEL' }) => api.patch<Reminder>(`/reminders/${r.id}`, body),
    onSuccess: () => {
      setMode('view')
      return queryClient.invalidateQueries({ queryKey: ['reminders'] })
    },
  })
  const open = r.status === 'PENDING' || r.status === 'RESCHEDULE_REQUESTED'

  function saveTime(e: FormEvent) {
    e.preventDefault()
    const problem = timeProblem(time)
    setTimeError(problem)
    if (!problem) change.mutate({ action: 'RESCHEDULE', scheduledAt: new Date(time).toISOString() })
  }

  return (
    <li className="entry">
      <Avatar name={r.patientName} />
      <div className="main">
        <span>
          <strong>{isDoctor ? <Link to={`/patients/${r.patientId}`}>{r.patientName}</Link> : r.patientName}</strong>{' '}
          <a href={`tel:${r.patientPhone}`}>{r.patientPhone}</a>
        </span>
        <span>{r.sentAt ? `Sent ${formatDateTime(r.sentAt)}` : `Planned for ${formatDateTime(r.scheduledAt)}`}</span>
        <span className="muted">Follow-up due {formatDay(r.dueDate)} · {r.doctorName}</span>
        {r.cancelReason && <span className="muted">{REASONS[r.cancelReason] ?? `It could not be delivered (${r.cancelReason})`}</span>}
      </div>
      {isDoctor && mode === 'view' && (
        <div className="actions">
          <button type="button" className="link" onClick={() => {
            setTime(toLocalInput(new Date(Math.max(new Date(r.scheduledAt).getTime(), Date.now() + 24 * 3600_000))))
            setTimeError(undefined)
            change.reset()
            setMode('time')
          }}><Calendar />{r.sentAt || !open ? 'Send another' : 'Change time'}</button>
          {open && <button type="button" className="link remove" onClick={() => { change.reset(); setMode('cancel') }}><BellSlash />Cancel reminder</button>}
        </div>
      )}
      {mode === 'time' && (
        <form className="below panel" onSubmit={saveTime} noValidate>
          <Field label="Send at" error={timeError} hint={`The message still names ${formatDay(r.dueDate)} as the due date`}>
            {(p) => <input {...p} type="datetime-local" className="narrow" autoFocus value={time} onChange={(e) => { setTime(e.target.value); setTimeError(e.target.value > '1900' ? timeProblem(e.target.value) : undefined) }} />}
          </Field>
          <div className="actions">
            <button type="submit" disabled={change.isPending}>Save time</button>
            <button type="button" className="secondary" onClick={() => setMode('view')}>Back</button>
          </div>
        </form>
      )}
      {mode === 'cancel' && (
        <div className="below panel">
          <p>No reminder will be sent to {r.patientName}.</p>
          <div className="actions">
            <button type="button" className="danger" autoFocus disabled={change.isPending} onClick={() => change.mutate({ action: 'CANCEL' })}>Yes, cancel it</button>
            <button type="button" className="secondary" onClick={() => setMode('view')}>Keep it</button>
          </div>
        </div>
      )}
      {change.error && <div className="below"><Alert>{errorMessage(change.error)}</Alert></div>}
    </li>
  )
}
