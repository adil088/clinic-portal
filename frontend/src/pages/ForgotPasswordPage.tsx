import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { api, errorMessage } from '../api/client'
import { signedOut, useSession } from '../api/session'
import { NewPasswordFields } from '../components/adminFields'
import { Alert, Field } from '../components/ui'

export function ForgotPasswordPage() {
  const session = useSession()
  const navigate = useNavigate()
  const typed = (useLocation().state as { email?: string } | null)?.email ?? ''
  const [email, setEmail] = useState(typed)
  const [sent, setSent] = useState(false)
  const send = useMutation({
    mutationFn: () => api.post('/auth/forgot-password', { email: email.trim() }),
    onSuccess: () => setSent(true),
  })
  const reset = useMutation({
    mutationFn: (body: { otp: string; newPassword: string }) => api.post('/auth/reset-password', { email: email.trim(), ...body }),
    onSuccess: () => {
      signedOut('Password changed. Sign in with the new one.')
      void navigate('/login', { replace: true })
    },
  })
  if (session.status === 'signedIn') return <Navigate to="/" replace />

  if (!sent) {
    return (
      <main className="login">
        <form className="card" onSubmit={(e) => { e.preventDefault(); send.mutate() }}>
          <h1>Forgot password</h1>
          <p className="muted">We will email you a code to set a new one.</p>
          <Field label="Email">
            {(p) => <input {...p} type="email" autoComplete="username" required autoFocus value={email} onChange={(e) => setEmail(e.target.value)} />}
          </Field>
          {send.error && <Alert>{errorMessage(send.error)}</Alert>}
          <button type="submit" disabled={send.isPending}>{send.isPending ? 'Sending…' : 'Email me a code'}</button>
          <p className="after"><Link to="/login">Back to sign in</Link></p>
        </form>
      </main>
    )
  }
  return (
    <main className="login">
      <form className="card" onSubmit={(e) => {
        e.preventDefault()
        const form = new FormData(e.currentTarget)
        reset.mutate({ otp: String(form.get('code')), newPassword: String(form.get('new')) })
      }}>
        <h1>Set a new password</h1>
        {/* the server does not say whether the account exists, so neither does this text */}
        <p>If {email.trim()} has an account, an 8-digit code is on its way. It is valid for 10 minutes. Check the spam folder too.</p>
        <input type="email" autoComplete="username" value={email} readOnly hidden />
        <Field label="Code from the email">
          {(p) => <input {...p} name="code" inputMode="numeric" autoComplete="one-time-code" required autoFocus pattern="[0-9]{8}" maxLength={8} title="8 digits" />}
        </Field>
        <NewPasswordFields />
        {reset.error && <Alert>{errorMessage(reset.error)}</Alert>}
        <button type="submit" disabled={reset.isPending}>{reset.isPending ? 'Saving…' : 'Save new password'}</button>
        <p className="after"><button type="button" className="link" onClick={() => { reset.reset(); setSent(false) }}>No email? Try again</button></p>
      </form>
    </main>
  )
}
