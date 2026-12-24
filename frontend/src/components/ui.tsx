import { useId, type ReactElement, type ReactNode } from 'react'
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

export function Alert({ kind = 'error', children }: { kind?: 'error' | 'success' | 'warning'; children: ReactNode }) {
  return <div className={`alert ${kind}`} role={kind === 'error' ? 'alert' : 'status'}>{children}</div>
}

/** Loading and error states of a query. */
export function QueryState({ query }: { query: { isPending: boolean; error: unknown; refetch: () => unknown } }) {
  if (query.error) {
    return <Alert>{errorMessage(query.error)} <button type="button" className="link" onClick={() => query.refetch()}>Try again</button></Alert>
  }
  return query.isPending ? <p className="muted" role="status">Loading…</p> : null
}
