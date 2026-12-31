import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import type { ClinicSummary } from '../api/types'
import { Bars, Stat } from '../components/figures'
import { ChatText, Clipboard, FirstAidKit, People, Rupee, Stethoscope } from '../components/icons'
import { Field, PageHead, QueryState } from '../components/ui'
import { usePatientChannel } from '../lib/channel'
import { formatRupees, today } from '../lib/format'

const daysAgo = (days: number) => today(new Date(new Date().setDate(new Date().getDate() - days)))

export function OverviewPage() {
  const { isEmail } = usePatientChannel()
  const [from, setFrom] = useState(() => `${today().slice(0, 8)}01`)
  const [to, setTo] = useState(() => today())
  const periods = [['Today', today()], ['Last 7 days', daysAgo(6)], ['This month', `${today().slice(0, 8)}01`]] as const
  const badRange = !!from && !!to && to < from
  const enabled = !!from && !!to && !badRange
  const query = useQuery({
    queryKey: ['clinic-summary', from, to],
    queryFn: () => api.get<ClinicSummary>(`/reports/clinic/summary?from=${from}&to=${to}`),
    enabled,
  })
  const s = enabled ? query.data : undefined
  return (
    <>
      <PageHead title="Overview"><p className="muted">How the clinic is doing.</p></PageHead>
      <div className="filters">
        <Field label="From">{(p) => <input {...p} type="date" required value={from} onChange={(e) => setFrom(e.target.value)} />}</Field>
        <Field label="To" error={badRange ? 'Must not be before From' : undefined}>{(p) => <input {...p} type="date" required value={to} onChange={(e) => setTo(e.target.value)} />}</Field>
        <div className="field segments" role="group" aria-label="Period">
          {periods.map(([label, start]) => (
            <button key={label} type="button" aria-pressed={from === start && to === today()} onClick={() => { setFrom(start); setTo(today()) }}>{label}</button>
          ))}
        </div>
      </div>
      {enabled ? <QueryState query={query} /> : !badRange && <p className="muted">Choose both dates.</p>}
      {s && (
        <>
          <dl className="stats">
            <Stat icon={Stethoscope} label="Visits" value={s.totalVisits} />
            <Stat icon={People} tone="blue" label="Patients" value={s.uniquePatients} />
            <Stat icon={Rupee} tone="amber" label="Consultation fees" value={formatRupees(s.consultationFees)} />
          </dl>
          {s.totalVisits === 0 && <p>No visits in this period. If the clinic is new, <Link to="/staff">add its doctors</Link> first.</p>}
          <div className="columns">
            <Bars icon={FirstAidKit} title="Doctors" unit="Visits" extra={['Patients', 'Fees']}
              rows={s.doctors.map((d) => ({ key: d.doctorId, name: d.doctorName, count: d.visits, extra: [d.uniquePatients, formatRupees(d.fees)] }))} />
            <Bars icon={Clipboard} title="Top diagnoses" unit="Cases" rows={s.topDiagnoses} />
            <Bars icon={ChatText} title="Messages to patients" unit="Messages" rows={[
              { name: 'Sent', count: s.messages.sent },
              ...(isEmail ? [] : [{ name: 'Delivered', count: s.messages.delivered }]),
              { name: 'Failed', count: s.messages.failed },
              { name: 'Not sent (off, no consent or no address)', count: s.messages.skipped },
            ]} />
          </div>
        </>
      )}
    </>
  )
}
