import { useMutation, useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { api, errorMessage } from '../api/client'
import { useSession } from '../api/session'
import type { NotificationResult, Visit, VisitSaved } from '../api/types'
import { BloodPressure, Breath, Clipboard, FilePdf, Pencil, Person, Pill, Prescription, Pulse, Send, Thermometer, Weight, type Icon } from '../components/icons'
import { Alert, PageHead, QueryState, Tile } from '../components/ui'
import { usePatientChannel } from '../lib/channel'
import { formatDateTime, formatDay, timingLabel, visitTypeLabel } from '../lib/format'

const EDIT_WINDOW_MS = 24 * 60 * 60 * 1000

export function VisitPage() {
  const { visitId = '' } = useParams()
  const session = useSession()
  const saved = (useLocation().state as { saved?: VisitSaved } | null)?.saved
  const query = useQuery({ queryKey: ['visit', visitId], queryFn: () => api.get<Visit>(`/visits/${visitId}`) })
  if (!query.data) return <QueryState query={query} />

  const visit = query.data
  const mine = session.status === 'signedIn' && session.user.doctorId === visit.doctorId
  const editable = mine && Date.now() - new Date(visit.visitDate).getTime() < EDIT_WINDOW_MS
  const v = visit.vitals
  const vitals = ([
    [BloodPressure, 'BP', v?.bp, ' mmHg'], [Pulse, 'Pulse', v?.pulse, '/min'], [Thermometer, 'Temp', v?.tempF, ' °F'],
    [Weight, 'Weight', v?.weightKg, ' kg'], [Breath, 'SpO₂', v?.spo2, '%'],
  ] satisfies [Icon, string, string | number | null | undefined, string][]).filter(([, , value]) => value != null && value !== '')
  const facts: [string, ReactNode][] = [
    ['Complaint', visit.chiefComplaint],
    ['Symptoms and findings', visit.symptoms],
    ['Vitals', vitals.length > 0 && <div className="measures">{vitals.map(([Icon, label, value, unit]) => <span key={label}><Icon /><small>{label}</small> {value}{unit}</span>)}</div>],
    ['Diagnosis', visit.diagnoses.map((d) => d.name).join(', ')],
    ['Advice', visit.advice],
    ['Private notes', visit.clinicalNotes],
    ['Follow-up date', visit.followUpDate && formatDay(visit.followUpDate)],
  ]
  return (
    <>
      {saved?.visitId === visit.id && <SavedBanner saved={saved} />}
      <PageHead title={`Visit of ${visit.patientName}`} tab="Visit" actions={
        <>
          <Link className="button secondary" to={`/patients/${visit.patientId}`}><Person />Patient</Link>
          {editable && <Link className="button secondary" to={`/visits/${visit.id}/edit`}><Pencil />Edit visit</Link>}
        </>
      }>
        <p className="muted">{formatDateTime(visit.visitDate)} · {visitTypeLabel[visit.visitType]} · {visit.doctorName}</p>
      </PageHead>
      <section className="card">
        <h2><Clipboard />Findings</h2>
        <dl className="facts">
          {facts.filter(([, value]) => value).map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
        </dl>
      </section>
      {visit.prescription && <PrescriptionCard prescription={visit.prescription} />}
    </>
  )
}

function SavedBanner({ saved }: { saved: VisitSaved }) {
  const { by, isEmail } = usePatientChannel()
  return (
    <>
      <Alert kind="success">
        Visit saved.
        {saved.messageStatus === 'QUEUED' && ` The prescription is on its way to the patient ${by}.`}
        {saved.reminderScheduledFor && ` Follow-up reminder: ${formatDateTime(saved.reminderScheduledFor)}.`}
      </Alert>
      {saved.messageStatus === 'SKIPPED' && (
        <Alert kind="warning">The prescription was not sent {by}, because the patient has not agreed{isEmail && ', has no email address'} or the clinic has turned it off. Print the PDF instead.</Alert>
      )}
    </>
  )
}

function PrescriptionCard({ prescription }: { prescription: NonNullable<Visit['prescription']> }) {
  const { by, messages, isEmail } = usePatientChannel()
  const pdf = useMutation({
    mutationFn: async () => {
      // opened during the click, otherwise the browser blocks it as a pop-up
      const tab = window.open('', '_blank')
      try {
        const { url } = await api.get<{ url: string }>(`/prescriptions/${prescription.id}/pdf`)
        if (tab) {
          tab.opener = null
          tab.location.replace(url)
        } else window.location.assign(url)
      } catch (e) {
        tab?.close()
        throw e
      }
    },
  })
  const resend = useMutation({ mutationFn: () => api.post<NotificationResult>(`/prescriptions/${prescription.id}/resend`) })
  return (
    <section className="card">
      <h2><Prescription />Prescription{prescription.revised && ' (revised)'}</h2>
      <p className="muted">{formatDay(prescription.startDate)} to {formatDay(prescription.endDate)}</p>
      <ul className="rx">
        {prescription.items.map((i, index) => (
          <li key={index}>
            <Tile icon={Pill} tone="violet" />
            <div className="main">
              <strong>{i.medicineName}</strong>
              <span>{[i.dosage, i.frequency, i.timing && timingLabel[i.timing], `${i.durationDays} day${i.durationDays === 1 ? '' : 's'}`, i.quantity && `Qty ${i.quantity}`].filter(Boolean).join(' · ')}</span>
            {i.instructions && <span className="muted">{i.instructions}</span>}
            </div>
          </li>
        ))}
      </ul>
      {(pdf.error ?? resend.error) && <Alert>{errorMessage(pdf.error ?? resend.error)}</Alert>}
      {resend.data && (resend.data.status === 'SKIPPED' || resend.data.status === 'FAILED'
        ? <Alert kind="warning">Not sent: the patient has not agreed to {messages}{isEmail && ', has no email address'}, or the clinic has turned them off.</Alert>
        : <Alert kind="success">The prescription is being sent again.</Alert>)}
      <div className="actions">
        <button type="button" disabled={pdf.isPending} onClick={() => pdf.mutate()}><FilePdf />{pdf.isPending ? 'Opening…' : 'Open PDF'}</button>
        <button type="button" className="secondary" disabled={resend.isPending} onClick={() => resend.mutate()}><Send />Send again {by}</button>
      </div>
    </section>
  )
}
