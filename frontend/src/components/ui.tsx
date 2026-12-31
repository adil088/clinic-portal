import { useEffect, useId, useState, type ComponentProps, type ReactElement, type ReactNode } from 'react'
import { errorMessage } from '../api/client'
import { CaretLeft, CaretRight, CheckCircle, Eye, EyeSlash, Spinner, Tray, Warning, WarningCircle, type Icon } from './icons'

export interface FieldProps {
  id: string
  'aria-invalid': boolean
  'aria-describedby': string | undefined
}

/** Title of a page, with what can be done there. `tab` replaces the title in the browser tab, e.g. for a patient's name. */
export function PageHead({ title, tab, children, actions }: { title: string; tab?: string; children?: ReactNode; actions?: ReactNode }) {
  useEffect(() => {
    document.title = `${tab ?? title} · Clinic Portal`
    return () => { document.title = 'Clinic Portal' }
  }, [tab, title])
  return (
    <div className="page-head">
      <div>
        <h1>{title}</h1>
        {children}
      </div>
      {actions && <div className="actions">{actions}</div>}
    </div>
  )
}

const TONES = ['teal', 'blue', 'violet', 'amber', 'rose'] as const
export type Tone = (typeof TONES)[number]

export function Avatar({ name, big }: { name: string; big?: boolean }) {
  const words = name.replace(/^(dr|mr|mrs|ms)\.?\s+/i, '').split(/\s+/).filter(Boolean)
  const initials = [words[0], words.length > 1 ? words[words.length - 1] : undefined].map((w) => w?.[0] ?? '').join('')
  // the same person always has the same colour, which helps to tell the rows of a list apart
  const tone = TONES[[...name].reduce((sum, c) => sum + c.charCodeAt(0), 0) % TONES.length]
  return <span className={`avatar ${tone}${big ? ' big' : ''}`} aria-hidden="true">{initials.toUpperCase()}</span>
}

export const Tile = ({ icon: Icon, tone = 'teal' }: { icon: Icon; tone?: Tone }) => <span className={`tile ${tone}`} aria-hidden="true"><Icon /></span>

export function Tag({ icon: Icon, tone = '', children }: { icon?: Icon; tone?: '' | 'good' | 'bad' | 'wait' | 'quiet'; children: ReactNode }) {
  return <span className={`tag ${tone}`}>{Icon && <Icon />}{children}</span>
}

export function Empty({ icon = Tray, children }: { icon?: Icon; children: ReactNode }) {
  return <div className="card empty"><Tile icon={icon} /><p role="status">{children}</p></div>
}

export function Field({ label, icon: Icon, required, error, hint, className, children }: {
  label: string
  icon?: Icon
  /** Marks the label; the box itself needs its own `required`. */
  required?: boolean
  error?: string
  hint?: string
  className?: string
  children: (props: FieldProps) => ReactElement
}) {
  const id = useId()
  const note = error ?? hint
  return (
    <div className={`field ${className ?? ''}`}>
      <label htmlFor={id} className={required ? 'required' : undefined}>{Icon && <Icon />}{label}</label>
      {children({ id, 'aria-invalid': !!error, 'aria-describedby': note ? `${id}-note` : undefined })}
      {note && <div id={`${id}-note`} className={error ? 'field-error' : 'hint'}>{error && <WarningCircle />}{note}</div>}
    </div>
  )
}

/** A password box whose text can be shown, because typing it blind on a phone goes wrong. */
export function PasswordInput(props: Omit<ComponentProps<'input'>, 'type'>) {
  const [shown, setShown] = useState(false)
  return (
    <div className="password">
      <input {...props} type={shown ? 'text' : 'password'} autoCapitalize="none" spellCheck={false} />
      <button type="button" onClick={() => setShown(!shown)}>{shown ? <EyeSlash /> : <Eye />}<span className="sr">{shown ? 'Hide' : 'Show'} password</span></button>
    </div>
  )
}

/** A button that asks once more, in place, before doing something with consequences. */
export function ConfirmAction({ icon: Icon, label, question, confirm, danger, pending, onConfirm }: {
  icon?: Icon
  label: string
  question: string
  confirm: string
  /** Takes something away from people. */
  danger?: boolean
  pending: boolean
  onConfirm: () => void
}) {
  const [asking, setAsking] = useState(false)
  if (!asking) return <button type="button" className={`link${danger ? ' remove' : ''}`} disabled={pending} onClick={() => setAsking(true)}>{Icon && <Icon />}{label}</button>
  return (
    <div className="below panel">
      <p>{question}</p>
      <div className="actions">
        <button type="button" className={danger ? 'danger' : undefined} autoFocus disabled={pending} onClick={() => { setAsking(false); onConfirm() }}>{confirm}</button>
        <button type="button" className="secondary" onClick={() => setAsking(false)}>Back</button>
      </div>
    </div>
  )
}

export function Alert({ kind = 'error', children }: { kind?: 'error' | 'success' | 'warning'; children: ReactNode }) {
  const Icon = { error: WarningCircle, success: CheckCircle, warning: Warning }[kind]
  return <div className={`alert ${kind}`} role={kind === 'error' ? 'alert' : 'status'}><Icon /><div>{children}</div></div>
}

export function Pager({ page, totalPages, onChange, previous = 'Previous', next = 'Next' }: {
  page: number
  totalPages: number
  onChange: (page: number) => void
  previous?: string
  next?: string
}) {
  if (totalPages <= 1) return null
  return (
    <div className="pager">
      <button type="button" className="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}><CaretLeft />{previous}</button>
      <span>Page {page + 1} of {totalPages}</span>
      <button type="button" className="secondary" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>{next}<CaretRight /></button>
    </div>
  )
}

/** Loading and error states of a query. */
export function QueryState({ query }: { query: { isPending: boolean; error: unknown; refetch: () => unknown } }) {
  if (query.error) {
    return <Alert>{errorMessage(query.error)} <button type="button" className="link" onClick={() => query.refetch()}>Try again</button></Alert>
  }
  return query.isPending ? <p className="loading" role="status"><Spinner className="spin" />Loading…</p> : null
}
