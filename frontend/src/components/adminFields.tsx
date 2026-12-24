import { Sparkles } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import type { ClinicDetails, DoctorDetails } from '../api/types'
import { suggestPassword, texts } from '../lib/forms'
import { rules } from '../lib/rules'
import { CheckedField } from './CheckedField'
import { Field } from './ui'

/** The first password of someone else, so it is readable: the admin has to pass it on. */
export function FirstPassword() {
  const [value, setValue] = useState('')
  return (
    <>
      <CheckedField label="First password" hint="At least 10 characters. Give it to them; they can change it in their account."
        rule={rules.newPassword} required name="password" autoComplete="off" spellCheck={false} value={value} onChange={setValue} />
      <div className="field"><button type="button" className="link" onClick={() => setValue(suggestPassword())}><Sparkles />Suggest a password</button></div>
    </>
  )
}

/** The person's own new password, as the form field "new". */
export function NewPasswordFields() {
  const [value, setValue] = useState('')
  const [repeat, setRepeat] = useState('')
  const repeatRef = useRef<HTMLInputElement>(null)
  const different = value === repeat ? '' : 'The two new passwords differ'
  useEffect(() => repeatRef.current?.setCustomValidity(different), [different])
  return (
    <>
      <CheckedField label="New password" hint="At least 10 characters" rule={rules.newPassword}
        required name="new" type="password" autoComplete="new-password" value={value} onChange={setValue} />
      <Field label="Repeat new password" required error={repeat && !value.startsWith(repeat) ? different : undefined}>
        {(p) => <input {...p} ref={repeatRef} type="password" required autoComplete="new-password" value={repeat} onChange={(e) => setRepeat(e.target.value)} />}
      </Field>
    </>
  )
}

export function ClinicFields({ clinic }: { clinic?: ClinicDetails }) {
  return (
    <div className="grid">
      <CheckedField label="Clinic name" rule={rules.printable(200)} name="name" required defaultValue={clinic?.name} />
      <Field label="Type">
        {(p) => (
          <select {...p} name="type" defaultValue={clinic?.type ?? 'CLINIC'}>
            <option value="CLINIC">Clinic</option>
            <option value="HOSPITAL">Hospital</option>
          </select>
        )}
      </Field>
      <CheckedField label="Clinic phone" hint="Mobile, or landline with its area code" rule={rules.contact} name="phone" type="tel" defaultValue={clinic?.phone} />
      <CheckedField label="Clinic email" rule={rules.email} name="email" type="email" defaultValue={clinic?.email} />
      <CheckedField label="Registration number" rule={rules.registrationNo(100)} name="registrationNo" defaultValue={clinic?.registrationNo} />
      <CheckedField label="Address" rule={rules.printable(300)} name="addressLine" defaultValue={clinic?.addressLine} />
      <CheckedField label="City" rule={rules.placeName} name="city" defaultValue={clinic?.city} />
      <CheckedField label="State" rule={rules.placeName} name="state" defaultValue={clinic?.state} />
      <CheckedField label="PIN code" rule={rules.pincode} name="pincode" defaultValue={clinic?.pincode} />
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
      <CheckedField label="Medical registration number" hint="Printed on every prescription" rule={rules.registrationNo(50)}
        name="registrationNo" required defaultValue={doctor?.registrationNo} />
      <CheckedField label="Qualification" rule={rules.printable(200)} name="qualification" placeholder="MBBS, MD" defaultValue={doctor?.qualification} />
      <CheckedField label="Specialization" rule={rules.printable(100)} name="specialization" defaultValue={doctor?.specialization} />
      <CheckedField label="Consultation fee (₹)" hint="Used in reports" rule={rules.fee} name="consultationFee" defaultValue={doctor?.consultationFee} />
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
