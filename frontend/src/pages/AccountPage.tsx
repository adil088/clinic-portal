import { KeyRound, RefreshCw, Save, ShieldCheck, Signature, Stethoscope } from 'lucide-react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, errorMessage } from '../api/client'
import { signedOut, useSession } from '../api/session'
import type { DoctorProfile } from '../api/types'
import { DoctorFields, NewPasswordFields, readDoctor } from '../components/adminFields'
import { CheckedField } from '../components/CheckedField'
import { Alert, Field, PageHead, QueryState } from '../components/ui'
import { rules } from '../lib/rules'

export function AccountPage() {
  const session = useSession()
  if (session.status !== 'signedIn') return null
  return (
    <>
      <PageHead title={session.user.fullName} tab="Account"><p className="muted">Your account and how you sign in.</p></PageHead>
      {session.user.role === 'DOCTOR' && <DoctorAccount />}
      {(session.user.role === 'SUPER_ADMIN' || session.user.role === 'CLINIC_ADMIN') && <TwoStepSettings />}
      <ChangePassword />
    </>
  )
}

function DoctorAccount() {
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: ['doctor-me'], queryFn: () => api.get<DoctorProfile>('/doctors/me') })
  const onSuccess = (updated: DoctorProfile) => queryClient.setQueryData(['doctor-me'], updated)
  const save = useMutation({ mutationFn: (form: FormData) => api.put<DoctorProfile>('/doctors/me', readDoctor(form)), onSuccess })
  const upload = useMutation({
    mutationFn: async (file: File) => {
      const body = new FormData()
      body.set('file', await shrink(file), 'signature.jpg')
      return api.put<DoctorProfile>('/doctors/me/signature', body)
    },
    onSuccess,
  })
  if (!query.data) return <QueryState query={query} />
  return (
    <>
      <form className="card" onChange={() => save.reset()} onSubmit={(e) => { e.preventDefault(); save.mutate(new FormData(e.currentTarget)) }}>
        <h2><Stethoscope />Doctor details</h2>
        <DoctorFields doctor={query.data} />
        {save.error && <Alert>{errorMessage(save.error)}</Alert>}
        {save.isSuccess && <Alert kind="success">Doctor details saved.</Alert>}
        <button type="submit" disabled={save.isPending}><Save />Save details</button>
      </form>
      <section className="card">
        <h2><Signature />Signature</h2>
        <p>{query.data.hasSignature ? 'Your signature is printed on new prescriptions.' : 'No signature yet. Sign on white paper and take a photo, cropped to the signature.'}</p>
        <Field label={query.data.hasSignature ? 'Replace signature' : 'Signature image'}>
          {(p) => (
            <input {...p} type="file" accept="image/png,image/jpeg" disabled={upload.isPending} onChange={(e) => {
              const file = e.target.files?.[0]
              e.target.value = '' // so that the same file can be chosen again
              if (file) upload.mutate(file)
            }} />
          )}
        </Field>
        {upload.error && <Alert>{upload.error instanceof UnreadableImage ? upload.error.message : errorMessage(upload.error)}</Alert>}
        {upload.isSuccess && <Alert kind="success">Signature saved.</Alert>}
      </section>
    </>
  )
}

class UnreadableImage extends Error {}

/** Phone photos are far bigger than the server accepts, and a signature is printed small. */
async function shrink(file: File): Promise<Blob> {
  const image = await createImageBitmap(file).catch(() => {
    throw new UnreadableImage('This file cannot be read. Choose a PNG or JPEG image.')
  })
  const scale = Math.min(1, 800 / Math.max(image.width, image.height))
  const canvas = document.createElement('canvas')
  canvas.width = Math.max(1, Math.round(image.width * scale))
  canvas.height = Math.max(1, Math.round(image.height * scale))
  const context = canvas.getContext('2d')!
  context.fillStyle = '#fff' // a transparent PNG would turn black as JPEG
  context.fillRect(0, 0, canvas.width, canvas.height)
  context.drawImage(image, 0, 0, canvas.width, canvas.height)
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new UnreadableImage('This image cannot be used.'))), 'image/jpeg', 0.9))
}

function TwoStepSettings() {
  const status = useQuery({ queryKey: ['two-step'], queryFn: () => api.get<{ recoveryCodesLeft: number }>('/auth/two-step') })
  const reset = useMutation({
    mutationFn: (code: string) => api.post('/auth/two-step/reset', { code }),
    onSuccess: () => signedOut('Sign in to set up two-step sign-in again.'),
  })
  const left = status.data?.recoveryCodesLeft
  return (
    <form className="card" onSubmit={(e) => { e.preventDefault(); reset.mutate(String(new FormData(e.currentTarget).get('code'))) }}>
      <h2><ShieldCheck />Two-step sign-in</h2>
      {left === undefined ? <QueryState query={status} /> : <p>{left === 1 ? '1 recovery code is' : `${left} recovery codes are`} left.</p>}
      <p className="muted">For a new phone or new recovery codes, set it up again. You will be signed out on all devices.</p>
      <CheckedField label="Current code" hint="From the authenticator app, or a recovery code" inputClass="narrow" rule={rules.signInCode}
        name="code" autoComplete="one-time-code" autoCapitalize="none" spellCheck={false} required />
      {reset.error && <Alert>{errorMessage(reset.error)}</Alert>}
      <button type="submit" disabled={reset.isPending}><RefreshCw />Set up again</button>
    </form>
  )
}

function ChangePassword() {
  const change = useMutation({
    mutationFn: (body: { currentPassword: string; newPassword: string }) => api.post('/auth/change-password', body),
    // the server ends every session of this user, this one included
    onSuccess: () => signedOut('Password changed. Sign in with the new one.'),
  })
  return (
    <form className="card" onSubmit={(e) => {
      e.preventDefault()
      const form = new FormData(e.currentTarget)
      change.mutate({ currentPassword: String(form.get('current')), newPassword: String(form.get('new')) })
    }}>
      <h2><KeyRound />Change password</h2>
      <p className="muted">You will be signed out on all devices.</p>
      <div className="grid">
        <Field label="Current password" required>{(p) => <input {...p} name="current" type="password" required maxLength={200} autoComplete="current-password" />}</Field>
        <NewPasswordFields />
      </div>
      {change.error && <Alert>{errorMessage(change.error)}</Alert>}
      <button type="submit" disabled={change.isPending}><KeyRound />Change password</button>
    </form>
  )
}
