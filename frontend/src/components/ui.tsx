import { useId, useState, type ReactElement, type ReactNode } from 'react'
import { errorMessage } from '../api/client'

export interface FieldProps {
  id: string
  'aria-invalid': boolean
  'aria-describedby': string | undefined
}

export function Field({ label, error, hint, className, children }: {
  label: string
  error?: string
  hint?: string
  className?: string
  children: (props: FieldProps) => ReactElement
}) {
  const id = useId()
  const note = error ?? hint
  return (
    <div className={`field ${className ?? ''}`}>
      <label htmlFor={id}>{label}</label>
      {children({ id, 'aria-invalid': !!error, 'aria-describedby': note ? `${id}-note` : undefined })}
      {note && <div id={`${id}-note`} className={error ? 'field-error' : 'hint'}>{note}</div>}
    </div>
  )
}

/** A button that asks once more, in place, before doing something with consequences. */
export function ConfirmAction({ label, question, confirm, pending, onConfirm }: {
  label: string
  question: string
  confirm: string
  pending: boolean
  onConfirm: () => void
}) {
  const [asking, setAsking] = useState(false)
  if (!asking) return <button type="button" className="link" disabled={pending} onClick={() => setAsking(true)}>{label}</button>
  return (
    <div className="below">
      <p>{question}</p>
      <div className="actions">
        <button type="button" autoFocus disabled={pending} onClick={() => { setAsking(false); onConfirm() }}>{confirm}</button>
        <button type="button" className="secondary" onClick={() => setAsking(false)}>Back</button>
      </div>
    </div>
  )
}

export function Alert({ kind = 'error', children }: { kind?: 'error' | 'success' | 'warning'; children: ReactNode }) {
  return <div className={`alert ${kind}`} role={kind === 'error' ? 'alert' : 'status'}>{children}</div>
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
      <button type="button" className="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>{previous}</button>
      <span>Page {page + 1} of {totalPages}</span>
      <button type="button" className="secondary" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>{next}</button>
    </div>
  )
}

/** Loading and error states of a query. */
export function QueryState({ query }: { query: { isPending: boolean; error: unknown; refetch: () => unknown } }) {
  if (query.error) {
    return <Alert>{errorMessage(query.error)} <button type="button" className="link" onClick={() => query.refetch()}>Try again</button></Alert>
  }
  return query.isPending ? <p className="muted" role="status">Loading…</p> : null
}
