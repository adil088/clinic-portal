import { ChevronLeft, ChevronRight, CircleAlert, CircleCheck, Inbox, LoaderCircle, TriangleAlert, type LucideIcon } from 'lucide-react'
import { useEffect, useId, useState, type ReactElement, type ReactNode } from 'react'
import { errorMessage } from '../api/client'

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

export function Avatar({ name, big }: { name: string; big?: boolean }) {
  const words = name.replace(/^(dr|mr|mrs|ms)\.?\s+/i, '').split(/\s+/).filter(Boolean)
  const initials = [words[0], words.length > 1 ? words[words.length - 1] : undefined].map((w) => w?.[0] ?? '').join('')
  return <span className={`avatar${big ? ' big' : ''}`} aria-hidden="true">{initials.toUpperCase()}</span>
}

export const Tile = ({ icon: Icon }: { icon: LucideIcon }) => <span className="tile" aria-hidden="true"><Icon /></span>

export function Tag({ icon: Icon, tone = '', children }: { icon?: LucideIcon; tone?: '' | 'good' | 'bad' | 'wait' | 'quiet'; children: ReactNode }) {
  return <span className={`tag ${tone}`}>{Icon && <Icon />}{children}</span>
}

export function Empty({ icon = Inbox, children }: { icon?: LucideIcon; children: ReactNode }) {
  return <div className="card empty"><Tile icon={icon} /><p role="status">{children}</p></div>
}

export function Field({ label, required, error, hint, className, children }: {
  label: string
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
      <label htmlFor={id} className={required ? 'required' : undefined}>{label}</label>
      {children({ id, 'aria-invalid': !!error, 'aria-describedby': note ? `${id}-note` : undefined })}
      {note && <div id={`${id}-note`} className={error ? 'field-error' : 'hint'}>{error && <CircleAlert />}{note}</div>}
    </div>
  )
}

/** A button that asks once more, in place, before doing something with consequences. */
export function ConfirmAction({ icon: Icon, label, question, confirm, pending, onConfirm }: {
  icon?: LucideIcon
  label: string
  question: string
  confirm: string
  pending: boolean
  onConfirm: () => void
}) {
  const [asking, setAsking] = useState(false)
  if (!asking) return <button type="button" className="link" disabled={pending} onClick={() => setAsking(true)}>{Icon && <Icon />}{label}</button>
  return (
    <div className="below panel">
      <p>{question}</p>
      <div className="actions">
        <button type="button" autoFocus disabled={pending} onClick={() => { setAsking(false); onConfirm() }}>{confirm}</button>
        <button type="button" className="secondary" onClick={() => setAsking(false)}>Back</button>
      </div>
    </div>
  )
}

export function Alert({ kind = 'error', children }: { kind?: 'error' | 'success' | 'warning'; children: ReactNode }) {
  const Icon = { error: CircleAlert, success: CircleCheck, warning: TriangleAlert }[kind]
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
      <button type="button" className="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}><ChevronLeft />{previous}</button>
      <span>Page {page + 1} of {totalPages}</span>
      <button type="button" className="secondary" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>{next}<ChevronRight /></button>
    </div>
  )
}

/** Loading and error states of a query. */
export function QueryState({ query }: { query: { isPending: boolean; error: unknown; refetch: () => unknown } }) {
  if (query.error) {
    return <Alert>{errorMessage(query.error)} <button type="button" className="link" onClick={() => query.refetch()}>Try again</button></Alert>
  }
  return query.isPending ? <p className="loading" role="status"><LoaderCircle className="spin" />Loading…</p> : null
}
