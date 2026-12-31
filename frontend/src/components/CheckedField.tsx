import { useEffect, useRef, useState, type ChangeEvent, type ComponentProps } from 'react'
import { accept, problem, type Rule } from '../lib/rules'
import type { Icon } from './icons'
import { Field, PasswordInput } from './ui'

type Passed = Pick<ComponentProps<'input'>, 'type' | 'name' | 'required' | 'placeholder' | 'autoComplete' | 'autoCapitalize' | 'autoFocus' | 'spellCheck' | 'list' | 'min' | 'max'>

/**
 * A text box that checks while typing. Give `value` and `onChange`, or `defaultValue` and `name` for a form that
 * is read as FormData; the browser does not submit such a form while a field has an error.
 */
export function CheckedField({ label, icon, hint, className, inputClass, rule, error, prefix, rows, value, defaultValue, onChange, ...input }: Passed & {
  label: string
  icon?: Icon
  hint?: string
  className?: string
  inputClass?: string
  rule: Rule
  /** Found by the form when saving; the field's own findings come first. */
  error?: string
  /** Shown in front of the box, e.g. +91. */
  prefix?: string
  /** Makes it a text area. */
  rows?: number
  value?: string
  defaultValue?: string | number | null
  onChange?: (value: string) => void
}) {
  const [own, setOwn] = useState(() => {
    const initial = String(defaultValue ?? '')
    return rule.clean ? rule.clean(initial) : initial
  })
  const [left, setLeft] = useState(false)
  const [note, setNote] = useState<string>()
  const ref = useRef<HTMLInputElement & HTMLTextAreaElement>(null)
  const text = value ?? own

  const final = problem(rule, text) ?? (input.required && !text.trim() ? 'Fill in this field' : undefined)
  useEffect(() => ref.current?.setCustomValidity(final ?? ''), [final])

  // Wrong keys are stopped before they enter the box, so the cursor stays where it is. Some phone keyboards do
  // not allow that; then `change` below puts the old text back.
  useEffect(() => {
    const box = ref.current
    if (!box) return
    const stop = (e: InputEvent) => {
      const { value: before, selectionStart: from, selectionEnd: to } = box
      if (!e.data || from === null || to === null || e.isComposing) return
      const next = accept(rule, before, before.slice(0, from) + e.data + before.slice(to))
      if (!next.note && (next.text !== before || from !== to)) return
      e.preventDefault()
      setNote(next.note)
    }
    box.addEventListener('beforeinput', stop)
    return () => box.removeEventListener('beforeinput', stop)
  }, [rule])

  function change(e: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) {
    const next = accept(rule, text, e.currentTarget.value)
    setNote(next.note)
    if (next.text === text) return
    setOwn(next.text)
    onChange?.(next.text)
  }

  const props = {
    ...input,
    ref,
    className: inputClass,
    value: text,
    inputMode: rule.inputMode,
    onChange: change,
    // later, because a message that appears during a click moves the button away from the pointer
    onBlur: () => setTimeout(() => { setLeft(true); setNote(undefined) }, 250),
    onInvalid: () => setLeft(true),
  }
  return (
    <Field label={label} icon={icon} required={input.required} hint={hint} className={className} error={note ?? (left ? final : problem(rule, text, false)) ?? error}>
      {(p) => rows
        ? <textarea {...p} {...props as object} rows={rows} />
        : input.type === 'password' ? <PasswordInput {...p} {...props} />
        : prefix ? <div className="prefixed"><span aria-hidden="true">{prefix}</span><input {...p} {...props} /></div> : <input {...p} {...props} />}
    </Field>
  )
}
