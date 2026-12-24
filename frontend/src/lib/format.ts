import type { Gender, Timing, VisitType } from '../api/types'

const date = new Intl.DateTimeFormat('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })
const dateTime = new Intl.DateTimeFormat('en-IN', { day: '2-digit', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit' })

/** "2026-12-24" is a calendar day, so it must not shift with the time zone. */
export const formatDay = (day: string) => date.format(new Date(`${day}T00:00:00`))
export const formatDate = (instant: string) => date.format(new Date(instant))
export const formatDateTime = (instant: string) => dateTime.format(new Date(instant))

export function today(now = new Date()) {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

/** Doses for small children depend on months and days, as on the printed prescription. */
export function age(dateOfBirth: string, now = new Date()) {
  const [y, m, d] = dateOfBirth.split('-').map(Number) as [number, number, number]
  const months = (now.getFullYear() - y) * 12 + now.getMonth() + 1 - m - (now.getDate() < d ? 1 : 0)
  if (months >= 60) return `${Math.floor(months / 12)} years`
  if (months >= 1) return `${months} month${months === 1 ? '' : 's'}`
  const days = Math.max(0, Math.floor((now.getTime() - new Date(y, m - 1, d).getTime()) / 86_400_000))
  return `${days} day${days === 1 ? '' : 's'}`
}

export const genderLabel: Record<Gender, string> = { MALE: 'Male', FEMALE: 'Female', OTHER: 'Other' }
export const visitTypeLabel: Record<VisitType, string> = { NEW: 'New problem', FOLLOW_UP: 'Follow-up', EMERGENCY: 'Emergency' }
export const timingLabel: Record<Timing, string> = {
  AFTER_FOOD: 'After food',
  BEFORE_FOOD: 'Before food',
  WITH_FOOD: 'With food',
  BEDTIME: 'At bedtime',
}

export const personLine = (p: { gender: Gender | null; dateOfBirth: string | null }) =>
  [p.dateOfBirth && age(p.dateOfBirth), p.gender && genderLabel[p.gender]].filter(Boolean).join(', ')

/** "98765 43210" or "+91..." becomes ten digits; null if it is not an Indian mobile number. */
export function indianMobile(input: string) {
  const digits = input.replace(/\D/g, '').replace(/^(0091|91|0)(?=\d{10}$)/, '')
  return /^[6-9]\d{9}$/.test(digits) ? digits : null
}

/**
 * The PDF font has only Latin letters: anything else would silently be missing from the printed
 * prescription, so such text is refused before saving.
 */
export const isPrintable = (text: string) => /^[\t\n\r\x20-\x7e\xa0-\xff–—‘’“”•…]*$/.test(text)
export const NOT_PRINTABLE = 'Use English letters; other scripts cannot be printed on the prescription yet'

/** Value of a datetime-local input, in this device's time zone. */
export function toLocalInput(date: Date) {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${today(date)}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** The current month first, as "2026-12". */
export function recentMonths(count: number, now = new Date()) {
  return Array.from({ length: count }, (_, i) => today(new Date(now.getFullYear(), now.getMonth() - i, 1)).slice(0, 7))
}

const month = new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric' })
export const formatMonth = (value: string) => month.format(new Date(`${value}-01T00:00:00`))

const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 })
export const formatRupees = (amount: number) => rupees.format(amount)

export const formatHour = (hour: number) => `${hour % 12 || 12} ${hour < 12 ? 'am' : 'pm'}`
