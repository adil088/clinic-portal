import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, errorMessage } from '../api/client'
import { signedOut, useSession } from '../api/session'
import type { DoctorProfile } from '../api/types'
import { DoctorFields, PASSWORD_RULE, readDoctor } from '../components/adminFields'
import { Alert, Field, QueryState } from '../components/ui'

export function AccountPage() {
  const session = useSession()
  if (session.status !== 'signedIn') return null
  return (
    <>
      <h1>{session.user.fullName}</h1>
      {session.user.role === 'DOCTOR' && <DoctorAccount />}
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
        <h2>Doctor details</h2>
        <DoctorFields doctor={query.data} />
        {save.error && <Alert>{errorMessage(save.error)}</Alert>}
        {save.isSuccess && <Alert kind="success">Doctor details saved.</Alert>}
        <button type="submit" disabled={save.isPending}>Save details</button>
      </form>
      <section className="card">
        <h2>Signature</h2>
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

function ChangePassword() {
  const [mismatch, setMismatch] = useState(false)
  const change = useMutation({
    mutationFn: (body: { currentPassword: string; newPassword: string }) => api.post('/auth/change-password', body),
    // the server ends every session of this user, this one included
    onSuccess: () => signedOut('Password changed. Sign in with the new one.'),
  })
  return (
    <form className="card" onSubmit={(e) => {
      e.preventDefault()
      const form = new FormData(e.currentTarget)
      const newPassword = String(form.get('new'))
      const same = newPassword === form.get('repeat')
      setMismatch(!same)
      if (same) change.mutate({ currentPassword: String(form.get('current')), newPassword })
    }}>
      <h2>Change password</h2>
      <p className="muted">You will be signed out on all devices.</p>
      <div className="grid">
        <Field label="Current password">{(p) => <input {...p} name="current" type="password" required autoComplete="current-password" />}</Field>
        <Field label="New password" hint="At least 10 characters">{(p) => <input {...p} {...PASSWORD_RULE} name="new" type="password" autoComplete="new-password" />}</Field>
        <Field label="Repeat new password" error={mismatch ? 'The two new passwords differ' : undefined}>
          {(p) => <input {...p} name="repeat" type="password" required autoComplete="new-password" onChange={() => setMismatch(false)} />}
        </Field>
      </div>
      {change.error && <Alert>{errorMessage(change.error)}</Alert>}
      <button type="submit" disabled={change.isPending}>Change password</button>
    </form>
  )
}
