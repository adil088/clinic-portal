import { useEffect, useRef, useState } from 'react'
import type { ClinicDetails, DoctorDetails } from '../api/types'
import { suggestPassword, texts } from '../lib/forms'
import { Field, PrintableInput } from './ui'

/** What the server accepts, checked by the browser before sending. */
export const PASSWORD_RULE = { required: true, pattern: '[ -~]{10,64}', title: '10 to 64 characters, English letters, digits and symbols' }

/** The first password of someone else, so it is readable: the admin has to pass it on. */
export function FirstPassword() {
  const [value, setValue] = useState('')
  return (
    <>
      <Field label="First password" hint="At least 10 characters. Give it to them; they can change it under their name at the top.">
        {(p) => <input {...p} {...PASSWORD_RULE} name="password" type="text" autoComplete="off" spellCheck={false} value={value} onChange={(e) => setValue(e.target.value)} />}
      </Field>
      <div className="field"><button type="button" className="link" onClick={() => setValue(suggestPassword())}>Suggest a password</button></div>
    </>
  )
}

/** The person's own new password, as the form field "new". */
export function NewPasswordFields() {
  const [value, setValue] = useState('')
  const [repeat, setRepeat] = useState('')
  const repeatRef = useRef<HTMLInputElement>(null)
  const problem = value === repeat ? '' : 'The two new passwords differ'
  useEffect(() => repeatRef.current?.setCustomValidity(problem), [problem])
  return (
    <>
      <Field label="New password" hint="At least 10 characters">
        {(p) => <input {...p} {...PASSWORD_RULE} name="new" type="password" autoComplete="new-password" value={value} onChange={(e) => setValue(e.target.value)} />}
      </Field>
      <Field label="Repeat new password" error={repeat.length >= value.length && problem ? problem : undefined}>
        {(p) => <input {...p} ref={repeatRef} type="password" required autoComplete="new-password" value={repeat} onChange={(e) => setRepeat(e.target.value)} />}
      </Field>
    </>
  )
}

export function ClinicFields({ clinic }: { clinic?: ClinicDetails }) {
  return (
    <div className="grid">
      <Field label="Clinic name">{(p) => <PrintableInput {...p} name="name" required maxLength={200} defaultValue={clinic?.name} />}</Field>
      <Field label="Type">
        {(p) => (
          <select {...p} name="type" defaultValue={clinic?.type ?? 'CLINIC'}>
            <option value="CLINIC">Clinic</option>
            <option value="HOSPITAL">Hospital</option>
          </select>
        )}
      </Field>
      <Field label="Clinic phone" hint="Mobile, or landline with its area code">{(p) => <input {...p} name="phone" type="tel" maxLength={20} defaultValue={clinic?.phone ?? ''} />}</Field>
      <Field label="Clinic email">{(p) => <input {...p} name="email" type="email" maxLength={150} defaultValue={clinic?.email ?? ''} />}</Field>
      <Field label="Registration number">{(p) => <PrintableInput {...p} name="registrationNo" maxLength={100} defaultValue={clinic?.registrationNo ?? ''} />}</Field>
      <Field label="Address">{(p) => <PrintableInput {...p} name="addressLine" maxLength={300} defaultValue={clinic?.addressLine ?? ''} />}</Field>
      <Field label="City">{(p) => <PrintableInput {...p} name="city" maxLength={100} defaultValue={clinic?.city ?? ''} />}</Field>
      <Field label="State">{(p) => <PrintableInput {...p} name="state" maxLength={100} defaultValue={clinic?.state ?? ''} />}</Field>
      <Field label="PIN code">{(p) => <PrintableInput {...p} name="pincode" inputMode="numeric" maxLength={10} defaultValue={clinic?.pincode ?? ''} />}</Field>
    </div>
  )
}

export function readClinic(form: FormData, timezone: string | null): ClinicDetails {
  const t = texts(form)
  return {
    name: t.name!, type: t.type as ClinicDetails['type'], registrationNo: t.registrationNo!, phone: t.phone!, email: t.email!,
    addressLine: t.addressLine!, city: t.city!, state: t.state!, pincode: t.pincode!, timezone,
  }
}

export function DoctorFields({ doctor }: { doctor?: DoctorDetails }) {
  return (
    <div className="grid">
      <Field label="Medical registration number" hint="Printed on every prescription">
        {(p) => <PrintableInput {...p} name="registrationNo" required maxLength={50} defaultValue={doctor?.registrationNo} />}
      </Field>
      <Field label="Qualification">{(p) => <PrintableInput {...p} name="qualification" maxLength={200} placeholder="MBBS, MD" defaultValue={doctor?.qualification ?? ''} />}</Field>
      <Field label="Specialization">{(p) => <PrintableInput {...p} name="specialization" maxLength={100} defaultValue={doctor?.specialization ?? ''} />}</Field>
      <Field label="Consultation fee (₹)" hint="Used in reports">
        {(p) => <input {...p} name="consultationFee" type="number" min={0} max={99999999} step="0.01" defaultValue={doctor?.consultationFee ?? ''} />}
      </Field>
    </div>
  )
}

export function readDoctor(form: FormData): DoctorDetails {
  const t = texts(form)
  return {
    registrationNo: t.registrationNo!, qualification: t.qualification!, specialization: t.specialization!,
    consultationFee: t.consultationFee ? Number(t.consultationFee) : null,
  }
}
