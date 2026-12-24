import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, errorMessage } from '../api/client'
import type { MonthlyReport } from '../api/types'
import { Bars, Stat } from '../components/figures'
import { Alert, Field, QueryState } from '../components/ui'
import { formatMonth, formatRupees, recentMonths } from '../lib/format'

const GENDERS: Record<string, string> = { MALE: 'Male', FEMALE: 'Female', OTHER: 'Other', UNKNOWN: 'Not recorded' }

export function ReportPage() {
  const months = recentMonths(24)
  const [month, setMonth] = useState(months[0]!)
  const index = months.indexOf(month)
  const query = useQuery({ queryKey: ['report', month], queryFn: () => api.get<MonthlyReport>(`/reports/doctor/monthly?month=${month}`) })
  return (
    <>
      <h1>Monthly report</h1>
      <div className="filters">
        <Field label="Month">
          {(p) => (
            <select {...p} value={month} onChange={(e) => setMonth(e.target.value)}>
              {months.map((m) => <option key={m} value={m}>{formatMonth(m)}</option>)}
            </select>
          )}
        </Field>
        <div className="actions field steps">
          <button type="button" className="secondary" aria-label="Previous month" disabled={index >= months.length - 1} onClick={() => setMonth(months[index + 1]!)}>‹</button>
          <button type="button" className="secondary" aria-label="Next month" disabled={index <= 0} onClick={() => setMonth(months[index - 1]!)}>›</button>
        </div>
      </div>
      <QueryState query={query} />
      {query.data && <Report key={month} report={query.data} current={index === 0} />}
    </>
  )
}

function Report({ report: r, current }: { report: MonthlyReport; current: boolean }) {
  const queryClient = useQueryClient()
  const download = useMutation({
    mutationFn: async (format: 'pdf' | 'xlsx') => {
      const url = URL.createObjectURL(await api.file(`/reports/doctor/monthly/export?month=${r.month}&format=${format}`))
      const link = document.createElement('a')
      link.href = url
      link.download = `report-${r.month}.${format}`
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 60_000)
    },
  })
  const recalculate = useMutation({
    mutationFn: () => api.post<MonthlyReport>(`/reports/doctor/monthly/regenerate?month=${r.month}`),
    onSuccess: (updated) => queryClient.setQueryData(['report', r.month], updated),
  })
  const error = download.error ?? recalculate.error

  return (
    <>
      {current && <p className="muted">This month so far.</p>}
      {r.totalVisits === 0 ? <p role="status">No visits in this month.</p> : <Numbers report={r} />}
      {error && <Alert>{errorMessage(error)}</Alert>}
      {recalculate.isSuccess && <Alert kind="success">The report is up to date.</Alert>}
      <div className="actions">
        {r.totalVisits > 0 && (
          <>
            <button type="button" disabled={download.isPending} onClick={() => download.mutate('pdf')}>Download PDF</button>
            <button type="button" className="secondary" disabled={download.isPending} onClick={() => download.mutate('xlsx')}>Download Excel</button>
          </>
        )}
        {!current && <button type="button" className="secondary" disabled={recalculate.isPending} onClick={() => recalculate.mutate()}>{recalculate.isPending ? 'Recalculating…' : 'Recalculate'}</button>}
      </div>
      {!current && <p className="hint">A finished month is saved on the 1st. Recalculate if visits were edited after that.</p>}
    </>
  )
}

function Numbers({ report: r }: { report: MonthlyReport }) {
  const { followUps, whatsapp } = r
  return (
    <>
      <dl className="stats">
        <Stat label="Visits" value={r.totalVisits} />
        <Stat label="Patients" value={r.uniquePatients} note={`${r.newPatients} new, ${r.returningPatients} returning`} />
        <Stat label="Follow-up visits" value={r.followUpVisits} />
        <Stat label="Visits per working day" value={r.averageVisitsPerDay} note={r.busiestWeekday ? `Busiest: ${r.busiestWeekday}` : undefined} />
        <Stat label="Consultation fees" value={formatRupees(r.consultationFees)} />
      </dl>
      <div className="columns">
        <Bars title="Top diagnoses" unit="Cases" extra={['Share', 'Last month']}
          rows={r.topDiagnoses.map((d) => ({ name: d.name, count: d.count, extra: [`${d.sharePercent}%`, d.previousMonthCount] }))} />
        <Bars title="Top medicines" unit="Prescriptions" rows={r.topMedicines} />
        <Bars title="Patients by age" unit="Patients" rows={r.ageBands.map((b) => ({ ...b, name: b.name === 'Unknown' ? 'Not recorded' : b.name.replace('-', ' to ') }))} />
        <Bars title="Patients by sex" unit="Patients" rows={r.genders.map((g) => ({ ...g, name: GENDERS[g.name] ?? g.name }))} />
        <Bars title="Follow-up reminders" unit="Patients" rows={[
          { name: 'Sent', count: followUps.reminded },
          { name: 'Delivered', count: followUps.delivered },
          { name: 'Read', count: followUps.read },
          { name: 'Came back within 7 days', count: followUps.returned },
        ]} />
        <Bars title="WhatsApp messages" unit="Messages" rows={[
          { name: 'Sent', count: whatsapp.sent },
          { name: 'Delivered', count: whatsapp.delivered },
          { name: 'Failed', count: whatsapp.failed },
          { name: 'Not sent (off or no consent)', count: whatsapp.skipped },
        ]} />
      </div>
    </>
  )
}
