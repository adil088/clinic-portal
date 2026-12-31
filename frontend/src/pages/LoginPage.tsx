import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useParams } from 'react-router'
import { errorMessage, login } from '../api/client'
import { useSession } from '../api/session'
import type { Role, TwoStepChallenge } from '../api/types'
import { AuthLayout } from '../components/AuthLayout'
import { CheckedField } from '../components/CheckedField'
import { ArrowLeft, Building, CallBell, CaretRight, ShieldCheck, SignIn, Spinner, Stethoscope, type Icon } from '../components/icons'
import { Alert, Field, PasswordInput, Tile, type Tone } from '../components/ui'
import { lastRole, roleLabel, roleOfPath, rolePath, ROLES } from '../lib/roles'
import { rules } from '../lib/rules'
import { TwoStep } from './TwoStep'

const ABOUT: Record<Role, [icon: Icon, tone: Tone, text: string]> = {
  DOCTOR: [Stethoscope, 'teal', 'Patients, visits and prescriptions'],
  RECEPTIONIST: [CallBell, 'amber', 'Register and find patients'],
  CLINIC_ADMIN: [Building, 'blue', 'Staff, settings and messages of a clinic'],
  SUPER_ADMIN: [ShieldCheck, 'violet', 'All clinics of the portal'],
}

interface Arrival {
  /** The page that was open, and who had it open. */
  from?: string
  userId?: string
  /** Asked for the choice, so the last role is not taken for granted. */
  choose?: boolean
}

function useArrival() {
  const session = useSession()
  const arrival = (useLocation().state ?? {}) as Arrival
  // back to the page that was open, but not to the one of somebody else who used this computer before
  const next = session.status !== 'signedIn' ? null
    : !arrival.userId || arrival.userId === session.user.id ? (arrival.from ?? '/') : '/'
  const notice = session.status === 'signedOut' ? session.notice : undefined
  return { arrival, next, notice }
}

/** Every role has its own sign-in. Whoever used this device last goes straight to theirs. */
export function ChooseLoginPage() {
  const { arrival, next, notice } = useArrival()
  if (next) return <Navigate to={next} replace />
  const last = lastRole()
  if (last && !arrival.choose) return <Navigate to={`/login/${rolePath[last]}`} replace state={arrival} />
  return (
    <AuthLayout>
      <div className="card">
        <h1>Welcome</h1>
        <p>Who is signing in?</p>
        {notice && <Alert kind="success">{notice}</Alert>}
        <ul className="list roles">
          {ROLES.map((role) => {
            const [icon, tone, text] = ABOUT[role]
            return (
              <li key={role}>
                <Link className="row" to={`/login/${rolePath[role]}`} state={arrival}>
                  <Tile icon={icon} tone={tone} />
                  <span className="main"><strong>{roleLabel[role]}</strong><span className="muted">{text}</span></span>
                  <CaretRight />
                </Link>
              </li>
            )
          })}
        </ul>
      </div>
    </AuthLayout>
  )
}

export function LoginPage() {
  const role = roleOfPath(useParams().role)
  return role ? <LoginForm key={role} role={role} /> : <Navigate to="/login" replace />
}

function LoginForm({ role }: { role: Role }) {
  const { arrival, next, notice } = useArrival()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [challenge, setChallenge] = useState<TwoStepChallenge | null>(null)

  if (next) return <Navigate to={next} replace />

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const secondStep = await login(role, email.trim(), password)
      if (secondStep) {
        setPassword('')
        setChallenge(secondStep)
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
        <div className="as"><Tile icon={ABOUT[role][0]} tone={ABOUT[role][1]} /><div><h1>{roleLabel[role]} sign-in</h1><p>{ABOUT[role][2]}</p></div></div>
        {notice && !error && <Alert kind="success">{notice}</Alert>}
        {error && <Alert>{error}</Alert>}
        <CheckedField label="Email" rule={rules.email} type="email" autoComplete="username" required autoFocus value={email} onChange={setEmail} />
        <Field label="Password" required>
          {(p) => <PasswordInput {...p} autoComplete="current-password" required maxLength={200} value={password} onChange={(e) => setPassword(e.target.value)} />}
        </Field>
        <button type="submit" disabled={busy}>{busy ? <Spinner className="spin" /> : <SignIn />}{busy ? 'Signing in…' : 'Sign in'}</button>
        <p className="after"><Link to="/forgot-password" state={{ email, role }}>Forgot password?</Link></p>
        <p className="after"><Link to="/login" state={{ ...arrival, choose: true }} className="action"><ArrowLeft />Choose another sign-in</Link></p>
      </form>
    </AuthLayout>
  )
}
