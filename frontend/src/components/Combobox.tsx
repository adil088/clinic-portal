import { useQuery } from '@tanstack/react-query'
import { useEffect, useId, useState } from 'react'
import type { Choice } from '../lib/visitForm'
import type { FieldProps } from './ui'

export interface Option {
  id: number
  text: string
  detail?: string
}

/**
 * Search box over a master list that also accepts free text. Editing the text after choosing drops the
 * chosen id, so what is saved is always what is on the screen.
 */
export function Combobox({ field, value, placeholder, queryKey, search, onChange, onCommit }: {
  field: FieldProps
  value: Choice
  placeholder?: string
  queryKey: string
  search: (q: string) => Promise<Option[]>
  onChange: (value: Choice) => void
  /** Called when an option is picked, or on Enter with free text. */
  onCommit?: (value: Choice) => void
}) {
  const listId = useId()
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  const [term, setTerm] = useState('')

  useEffect(() => {
    const timer = setTimeout(() => setTerm(value.text.trim()), 200)
    return () => clearTimeout(timer)
  }, [value.text])

  const { data } = useQuery({
    queryKey: [queryKey, term.toLowerCase()],
    queryFn: () => search(term),
    enabled: open && term.length >= 2,
    staleTime: 5 * 60_000,
  })
  // results of an older term must not be offered for the text now in the box
  const options = open && term.length >= 2 && term === value.text.trim() ? (data ?? []) : []

  const pick = (option: Option) => {
    const choice = { id: option.id, text: option.text }
    setOpen(false)
    setActive(-1)
    onChange(choice)
    onCommit?.(choice)
  }

  return (
    <div className="combobox">
      <input
        {...field}
        role="combobox"
        aria-expanded={options.length > 0}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={options[active] ? `${listId}-${active}` : undefined}
        autoComplete="off"
        maxLength={300}
        placeholder={placeholder}
        value={value.text}
        onChange={(e) => {
          setOpen(true)
          setActive(-1)
          onChange({ id: null, text: e.target.value })
        }}
        onBlur={() => setOpen(false)}
        onKeyDown={(e) => {
          if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
            if (!options.length) return
            e.preventDefault()
            const step = e.key === 'ArrowDown' ? 1 : -1
            setActive((a) => (a === -1 && step === -1 ? options.length - 1 : (a + step + options.length) % options.length))
          } else if (e.key === 'Enter') {
            e.preventDefault() // never submits the visit by accident
            const option = options[active]
            if (option) pick(option)
            else if (value.text.trim()) onCommit?.(value)
          } else if (e.key === 'Escape') setOpen(false)
        }}
      />
      <ul id={listId} role="listbox" hidden={!options.length}>
        {options.map((o, i) => (
          <li
            key={o.id}
            id={`${listId}-${i}`}
            role="option"
            aria-selected={i === active}
            onPointerDown={(e) => e.preventDefault() /* keep the focus in the input */}
            onClick={() => pick(o)}
          >
            {o.text}
            {o.detail && <span className="muted"> {o.detail}</span>}
          </li>
        ))}
      </ul>
    </div>
  )
}
