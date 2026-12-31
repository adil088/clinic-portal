import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import { errorMessage, login } from '../api/client'
import { useSession } from '../api/session'
import type { TwoStepChallenge } from '../api/types'
import { AuthLayout } from '../components/AuthLayout'
import { CheckedField } from '../components/CheckedField'
import { SignIn, Spinner } from '../components/icons'
import { Alert, Field, PasswordInput } from '../components/ui'
import { rules } from '../lib/rules'
import { TwoStep } from './TwoStep'

export function LoginPage() {
  const session = useSession()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [challenge, setChallenge] = useState<TwoStepChallenge | null>(null)

  if (session.status === 'signedIn') {
    // back to the page that was open, but not to the one of somebody else who used this computer before
    const { from = '/', userId } = (location.state ?? {}) as { from?: string; userId?: string }
    return <Navigate to={!userId || userId === session.user.id ? from : '/'} replace />
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const next = await login(email.trim(), password)
      if (next) {
        setPassword('')
        setChallenge(next)
      }
    } catch (err) {
      setError(errorMessage(err))
    }
    setBusy(false)
  }

  if (challenge) {
    return <AuthLayout><TwoStep challenge={challenge} onBack={(reason) => { setChallenge(null); setError(reason ?? null) }} /></AuthLayout>
  }

  return (
    <AuthLayout>
      <form className="card" onSubmit={submit}>
        <h1>Welcome back</h1>
        <p>Sign in to continue to your clinic.</p>
        {session.status === 'signedOut' && session.notice && !error && <Alert kind="success">{session.notice}</Alert>}
        {error && <Alert>{error}</Alert>}
        <CheckedField label="Email" rule={rules.email} type="email" autoComplete="username" required autoFocus value={email} onChange={setEmail} />
        <Field label="Password" required>
          {(p) => <PasswordInput {...p} autoComplete="current-password" required maxLength={200} value={password} onChange={(e) => setPassword(e.target.value)} />}
        </Field>
        <button type="submit" disabled={busy}>{busy ? <Spinner className="spin" /> : <SignIn />}{busy ? 'Signing in…' : 'Sign in'}</button>
        <p className="after"><Link to="/forgot-password" state={{ email }}>Forgot password?</Link></p>
      </form>
    </AuthLayout>
  )
}
