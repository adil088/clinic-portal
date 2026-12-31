import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError, errorMessage, verifyTwoStep } from '../api/client'
import { signedIn } from '../api/session'
import type { TwoStepChallenge, TwoStepResult } from '../api/types'
import { QrCode } from '../components/QrCode'
import { CheckedField } from '../components/CheckedField'
import { ArrowLeft, ArrowRight, Check, Copy, ShieldCheck } from '../components/icons'
import { Alert } from '../components/ui'
import { rules } from '../lib/rules'

/** Second step of an admin's sign-in; the first time it also sets up the authenticator app. */
export function TwoStep({ challenge: { challenge, setup }, onBack }: { challenge: TwoStepChallenge; onBack: (error?: string) => void }) {
  const [result, setResult] = useState<TwoStepResult | null>(null)
  const verify = useMutation({
    mutationFn: (code: string) => verifyTwoStep(challenge, code),
    // new recovery codes are shown only once, so they come before the portal opens
    onSuccess: (r) => (r.recoveryCodes.length ? setResult(r) : signedIn(r.session)),
    onError: (e) => { if (e instanceof ApiError && e.status === 401) onBack(e.message) },
  })
  if (result) return <RecoveryCodes codes={result.recoveryCodes} onDone={() => signedIn(result.session)} />
  return (
    <form className="card" onSubmit={(e) => {
      e.preventDefault()
      verify.mutate(String(new FormData(e.currentTarget).get('code')))
    }}>
      <h1>{setup ? 'Set up two-step sign-in' : 'Enter your code'}</h1>
      {setup ? (
        <>
          <p>Admins sign in with their password and a code from their phone.</p>
          <ol className="steps">
            <li>Install an authenticator app, such as Google Authenticator or Microsoft Authenticator.</li>
            <li>
              Scan this code with the app.
              <QrCode text={setup.appLink} label="Code to scan with the authenticator app" />
              Reading this on your phone? <a href={setup.appLink}>Open the app</a>, or type this key into it:
              <code className="key">{setup.secret.replace(/(.{4})(?=.)/g, '$1 ')}</code>
            </li>
            <li>Enter the 6 digits the app shows.</li>
          </ol>
        </>
      ) : <p>Open your authenticator app and enter the 6 digits for Clinic Portal.</p>}
      <CheckedField label="Code" hint={setup ? undefined : 'Lost your phone? Enter one of your recovery codes instead.'}
        rule={setup ? rules.digits(6) : rules.signInCode} name="code" autoComplete="one-time-code" autoCapitalize="none" spellCheck={false} required autoFocus={!setup} />
      {verify.error && <Alert>{errorMessage(verify.error)}</Alert>}
      <button type="submit" disabled={verify.isPending}><ShieldCheck />{verify.isPending ? 'Checking…' : 'Continue'}</button>
      <p className="after"><button type="button" className="link" onClick={() => onBack()}><ArrowLeft />Back to sign in</button></p>
    </form>
  )
}

function RecoveryCodes({ codes, onDone }: { codes: string[]; onDone: () => void }) {
  const [copied, setCopied] = useState(false)
  const readable = codes.map((c) => c.replace(/(.{4})(?=.)/g, '$1-'))
  return (
    <form className="card" onSubmit={(e) => { e.preventDefault(); onDone() }}>
      <h1>Save your recovery codes</h1>
      <p>If you lose your phone, each of these signs you in once. Keep them somewhere safe, not on the same phone. <strong>They will not be shown again.</strong></p>
      <ul className="codes">{readable.map((c) => <li key={c}><code>{c}</code></li>)}</ul>
      {/* browsers offer the clipboard on secure pages only; the codes can still be selected by hand */}
      {navigator.clipboard && (
        <button type="button" className="secondary" onClick={() => void navigator.clipboard.writeText(readable.join('\n')).then(() => setCopied(true), () => undefined)}>
          {copied ? <Check /> : <Copy />}{copied ? 'Copied' : 'Copy codes'}
        </button>
      )}
      <label className="check spaced"><input type="checkbox" required /> <span>I have saved these codes</span></label>
      <button type="submit"><ArrowRight />Open the portal</button>
    </form>
  )
}
