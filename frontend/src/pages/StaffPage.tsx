import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, errorMessage } from '../api/client'
import { useSession } from '../api/session'
import type { Page, Role, StaffMember } from '../api/types'
import { DoctorFields, FirstPassword, readDoctor } from '../components/adminFields'
import { CheckedField } from '../components/CheckedField'
import { CallBell, CheckCircle, PersonAdd, Prohibit, ShieldCheck, Stethoscope } from '../components/icons'
import { Alert, Avatar, ConfirmAction, Field, PageHead, Pager, QueryState, Tag } from '../components/ui'
import { formatDateTime } from '../lib/format'
import { texts } from '../lib/forms'
import { rules } from '../lib/rules'

const ROLES: Record<Exclude<Role, 'SUPER_ADMIN'>, string> = { DOCTOR: 'Doctor', RECEPTIONIST: 'Receptionist', CLINIC_ADMIN: 'Clinic admin' }

const ROLE_ICONS = { DOCTOR: Stethoscope, RECEPTIONIST: CallBell, CLINIC_ADMIN: ShieldCheck }

export function StaffPage() {
  const [adding, setAdding] = useState(false)
  const [added, setAdded] = useState<StaffMember | null>(null)
  const [page, setPage] = useState(0)
  const query = useQuery({
    queryKey: ['staff', page],
    queryFn: () => api.get<Page<StaffMember>>(`/clinic/users?page=${page}&size=20&sort=fullName&sort=id`),
  })
  return (
    <>
      <PageHead title={adding ? 'Add person' : 'Staff'}
        actions={!adding && <button type="button" onClick={() => { setAdded(null); setAdding(true) }}><PersonAdd />Add person</button>}>
        <p className="muted">{adding ? 'They sign in with the email and password you enter here.' : 'Everyone who can sign in for this clinic.'}</p>
      </PageHead>
      {added && <Alert kind="success">{added.fullName} can now sign in as {added.email}.</Alert>}
      {adding ? <AddPerson onClose={(person) => {
        setAdding(false)
        setAdded(person)
      }} /> : (
        <>
          <QueryState query={query} />
          {query.data && <ul className="list">{query.data.items.map((s) => <StaffRow key={s.id} person={s} onChanged={() => setAdded(null)} />)}</ul>}
          {query.data && <Pager page={page} totalPages={query.data.totalPages} onChange={setPage} />}
        </>
      )}
    </>
  )
}

function StaffRow({ person, onChanged }: { person: StaffMember; onChanged: () => void }) {
  const queryClient = useQueryClient()
  const session = useSession()
  const me = session.status === 'signedIn' && session.user.id === person.id
  const active = person.status === 'ACTIVE'
  const change = useMutation({
    mutationFn: () => api.patch<StaffMember>(`/clinic/users/${person.id}/status`, { status: active ? 'DISABLED' : 'ACTIVE' }),
    onSuccess: () => {
      onChanged()
      return queryClient.invalidateQueries({ queryKey: ['staff'] })
    },
  })
  return (
    <li className="entry">
      <Avatar name={person.fullName} />
      <div className="main">
        <span>
          <strong>{person.fullName}</strong> {person.role !== 'SUPER_ADMIN' && <Tag icon={ROLE_ICONS[person.role]}>{ROLES[person.role]}{me && ' (you)'}</Tag>}{' '}
          {!active && <Tag tone="bad" icon={Prohibit}>Disabled</Tag>}
        </span>
        <span className="muted">{[person.email, person.phone].filter(Boolean).join(' · ')}</span>
        <span className="muted">{person.lastLoginAt ? `Last signed in ${formatDateTime(person.lastLoginAt)}` : 'Has not signed in yet'}</span>
      </div>
      {!me && (
        <ConfirmAction key={person.status} pending={change.isPending} onConfirm={() => change.mutate()}
          icon={active ? Prohibit : CheckCircle}
          danger={active}
          label={active ? 'Disable' : 'Enable'}
          confirm={active ? 'Yes, disable' : 'Yes, enable'}
          question={active
            ? `${person.fullName} will not be able to sign in, and loses access within 15 minutes if signed in now. Their records stay.`
            : `${person.fullName} can sign in again with the same password.`} />
      )}
      {change.error && <div className="below"><Alert>{errorMessage(change.error)}</Alert></div>}
    </li>
  )
}

function AddPerson({ onClose }: { onClose: (person: StaffMember | null) => void }) {
  const queryClient = useQueryClient()
  const [role, setRole] = useState<keyof typeof ROLES>('DOCTOR')
  const add = useMutation({
    mutationFn: (form: FormData) => {
      const { fullName, email, phone } = texts(form)
      return api.post<StaffMember>('/clinic/users', {
        fullName, email, phone, password: form.get('password'), role, doctor: role === 'DOCTOR' ? readDoctor(form) : null,
      })
    },
    onSuccess: (person) => {
      void queryClient.invalidateQueries({ queryKey: ['staff'] })
      onClose(person)
    },
  })
  return (
    <form className="card" onSubmit={(e) => { e.preventDefault(); if (!add.isPending) add.mutate(new FormData(e.currentTarget)) }}>
      <Field label="Role" hint={role === 'CLINIC_ADMIN' ? 'Manages staff and settings; cannot see patients' : role === 'RECEPTIONIST' ? 'Finds and registers patients; sees no medical data' : undefined}>
        {(p) => (
          <select {...p} className="narrow" value={role} onChange={(e) => setRole(e.target.value as keyof typeof ROLES)}>
            {Object.entries(ROLES).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        )}
      </Field>
      <div className="grid">
        <CheckedField label="Full name" rule={rules.personName} name="fullName" required autoComplete="off" />
        <CheckedField label="Email" hint={role === 'DOCTOR' ? 'Used to sign in; the monthly report is sent here' : 'Used to sign in'} rule={rules.email} name="email" type="email" required autoComplete="off" />
        <CheckedField label="Phone" hint="Mobile" rule={rules.mobile} prefix="+91" name="phone" type="tel" autoComplete="off" />
      </div>
      {role === 'DOCTOR' && <DoctorFields />}
      <FirstPassword />
      {add.error && <Alert>{errorMessage(add.error)}</Alert>}
      <div className="actions">
        <button type="submit" disabled={add.isPending}><PersonAdd />{add.isPending ? 'Adding…' : 'Add'}</button>
        <button type="button" className="secondary" onClick={() => onClose(null)}>Cancel</button>
      </div>
    </form>
  )
}
