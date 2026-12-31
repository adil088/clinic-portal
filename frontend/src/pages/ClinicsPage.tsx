import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, errorMessage } from '../api/client'
import type { Clinic, Page, Plan } from '../api/types'
import { ClinicFields, FirstPassword, readClinic } from '../components/adminFields'
import { CheckedField } from '../components/CheckedField'
import { Building, CheckCircle, Hospital, PauseCircle, PlayCircle, Plus, ShieldCheck, Smartphone } from '../components/icons'
import { Alert, ConfirmAction, Empty, Field, PageHead, Pager, QueryState, Tag, Tile } from '../components/ui'
import { formatDate } from '../lib/format'
import { texts } from '../lib/forms'
import { rules } from '../lib/rules'

export function ClinicsPage() {
  const [adding, setAdding] = useState(false)
  const [added, setAdded] = useState<{ clinic: string; email: string } | null>(null)
  const [page, setPage] = useState(0)
  const query = useQuery({
    queryKey: ['clinics', page],
    queryFn: () => api.get<Page<Clinic>>(`/admin/clinics?page=${page}&size=20&sort=createdAt,desc&sort=id`),
  })
  return (
    <>
      <PageHead title={adding ? 'Add clinic' : 'Clinics'}
        actions={!adding && <button type="button" onClick={() => { setAdded(null); setAdding(true) }}><Plus />Add clinic</button>}>
        <p className="muted">{adding ? 'The clinic and the person who will manage it.' : 'Every clinic that uses the portal.'}</p>
      </PageHead>
      {added && <Alert kind="success">{added.clinic} is ready. Its admin can sign in as {added.email} and add doctors.</Alert>}
      {adding ? <AddClinic onClose={(result) => {
        setAdding(false)
        setAdded(result)
        setPage(0)
      }} /> : (
        <>
          <QueryState query={query} />
          {query.data?.items.length === 0 && <Empty icon={Building}>No clinics yet.</Empty>}
          {!!query.data?.items.length && <ul className="list">{query.data.items.map((c) => <ClinicRow key={c.id} clinic={c} onChanged={() => setAdded(null)} />)}</ul>}
          {query.data && <Pager page={page} totalPages={query.data.totalPages} onChange={setPage} />}
        </>
      )}
    </>
  )
}

function ClinicRow({ clinic, onChanged }: { clinic: Clinic; onChanged: () => void }) {
  const queryClient = useQueryClient()
  const active = clinic.status === 'ACTIVE'
  const change = useMutation({
    mutationFn: () => api.patch<Clinic>(`/admin/clinics/${clinic.id}/status`, { status: active ? 'SUSPENDED' : 'ACTIVE' }),
    onSuccess: () => {
      onChanged()
      return queryClient.invalidateQueries({ queryKey: ['clinics'] })
    },
  })
  return (
    <li className="entry">
      <Tile icon={clinic.type === 'HOSPITAL' ? Hospital : Building} tone={clinic.type === 'HOSPITAL' ? 'blue' : 'teal'} />
      <div className="main">
        <span><strong>{clinic.name}</strong> {active ? <Tag tone="good" icon={CheckCircle}>Active</Tag> : <Tag tone="bad" icon={PauseCircle}>Suspended</Tag>}</span>
        <span className="muted">{[clinic.city, clinic.phone, `Added ${formatDate(clinic.createdAt)}`].filter(Boolean).join(' · ')}</span>
      </div>
      <ConfirmAction key={clinic.status} pending={change.isPending} onConfirm={() => change.mutate()}
        icon={active ? PauseCircle : PlayCircle}
        danger={active}
        label={active ? 'Suspend' : 'Activate'}
        confirm={active ? 'Yes, suspend' : 'Yes, activate'}
        question={active
          ? `Nobody at ${clinic.name} will be able to sign in, and its messages stop. People already signed in lose access within 15 minutes. No data is deleted.`
          : `Everyone at ${clinic.name} can sign in again.`} />
      <ResetTwoStep clinic={clinic} />
      {change.error && <div className="below"><Alert>{errorMessage(change.error)}</Alert></div>}
    </li>
  )
}

function ResetTwoStep({ clinic }: { clinic: Clinic }) {
  const [open, setOpen] = useState(false)
  const reset = useMutation({
    mutationFn: (email: string) => api.post(`/admin/clinics/${clinic.id}/two-step/reset`, { email }),
    onSuccess: () => setOpen(false),
  })
  if (!open) {
    return (
      <>
        <button type="button" className="link" onClick={() => { reset.reset(); setOpen(true) }}><Smartphone />Admin lost phone</button>
        {reset.isSuccess && <div className="below"><Alert kind="success">Done. {reset.variables} sets up a new phone at the next sign-in.</Alert></div>}
      </>
    )
  }
  return (
    <form className="below panel" onSubmit={(e) => { e.preventDefault(); reset.mutate(String(new FormData(e.currentTarget).get('email')).trim()) }}>
      <p>Only needed when the recovery codes are lost too. Until the new phone is set up, the password alone is enough, so first call the admin on a number you know to make sure it is really them.</p>
      <CheckedField label="Email of the clinic admin" rule={rules.email} name="email" type="email" required autoComplete="off" autoFocus />
      {reset.error && <Alert>{errorMessage(reset.error)}</Alert>}
      <div className="actions">
        <button type="submit" disabled={reset.isPending}>Reset two-step sign-in</button>
        <button type="button" className="secondary" onClick={() => setOpen(false)}>Back</button>
      </div>
    </form>
  )
}

function AddClinic({ onClose }: { onClose: (added: { clinic: string; email: string } | null) => void }) {
  const queryClient = useQueryClient()
  const add = useMutation({
    mutationFn: async (form: FormData) => {
      const t = texts(form)
      const clinic = await api.post<Clinic>('/admin/clinics', {
        clinic: readClinic(form, null),
        admin: { fullName: t.adminName, email: t.adminEmail, phone: t.adminPhone, password: form.get('password') },
        plan: t.plan as Plan,
      })
      return { clinic: clinic.name, email: t.adminEmail! }
    },
    onSuccess: (result) => {
      void queryClient.invalidateQueries({ queryKey: ['clinics'] })
      onClose(result)
    },
  })
  return (
    <form onSubmit={(e) => { e.preventDefault(); if (!add.isPending) add.mutate(new FormData(e.currentTarget)) }}>
      <section className="card">
        <h2><Building />Clinic</h2>
        <ClinicFields />
        <Field label="Plan" hint="Only recorded for now; nothing is blocked when a trial ends">
          {(p) => (
            <select {...p} name="plan" className="narrow">
              <option value="TRIAL">Trial (30 days)</option>
              <option value="BASIC">Basic</option>
              <option value="PREMIUM">Premium</option>
            </select>
          )}
        </Field>
      </section>
      <section className="card">
        <h2><ShieldCheck />Clinic admin</h2>
        <div className="grid">
          <CheckedField label="Admin name" rule={rules.personName} name="adminName" required autoComplete="off" />
          <CheckedField label="Admin email" hint="Used to sign in" rule={rules.email} name="adminEmail" type="email" required autoComplete="off" />
          <CheckedField label="Admin phone" rule={rules.mobile} prefix="+91" name="adminPhone" type="tel" autoComplete="off" />
        </div>
        <FirstPassword />
      </section>
      {add.error && <Alert>{errorMessage(add.error)}</Alert>}
      <div className="actions">
        <button type="submit" disabled={add.isPending}><Plus />{add.isPending ? 'Adding…' : 'Add clinic'}</button>
        <button type="button" className="secondary" onClick={() => onClose(null)}>Cancel</button>
      </div>
    </form>
  )
}
