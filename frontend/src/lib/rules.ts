import { isPrintable, NOT_PRINTABLE, today } from './format'

/**
 * What a field accepts. The server enforces the same (Checks.java and the request records); change both together.
 * Text that can never become right is not taken at all, or is an error at once. Text that is only unfinished,
 * like five digits of a phone number, becomes an error when the field is left.
 */
export interface Rule {
  /** Applied first, e.g. to drop the spaces of a pasted phone number. */
  clean?: (text: string) => string
  /** Anything else is not taken, and `refused` says why. */
  allowed?: RegExp
  refused?: string
  max?: number | ((text: string) => number)
  tooLong?: string
  /** `done` is false while the person may still be typing. */
  check?: (text: string, done: boolean) => string | undefined
  inputMode?: 'numeric' | 'decimal' | 'tel' | 'email'
}

const limit = (rule: Rule, text: string) => (typeof rule.max === 'function' ? rule.max(text) : rule.max) ?? Infinity

/** The new content of a field, or the old one with the reason. */
export function accept(rule: Rule, before: string, typed: string): { text: string; note?: string } {
  const text = rule.clean ? rule.clean(typed) : typed
  // older records may break a rule; they must stay editable
  if (rule.allowed && !rule.allowed.test(text) && rule.allowed.test(before)) return { text: before, note: rule.refused }
  if (text.length > limit(rule, text) && text.length > before.length) {
    return { text: before, note: rule.tooLong ?? `At most ${limit(rule, text)} characters` }
  }
  return { text }
}

export function problem(rule: Rule, typed: string, done = true) {
  const text = (rule.clean ? rule.clean(typed) : typed).trim()
  if (!text) return undefined
  return rule.allowed && !rule.allowed.test(text) ? rule.refused : rule.check?.(text, done)
}

const separators = (text: string) => text.replace(/[\s().-]/g, '')

/** Ten digits. "+91" and "0" in front are dropped, also from a pasted number. */
const mobile: Rule = {
  clean: (text) => separators(text).replace(/^\+91(?=\d)/, '').replace(/^(0091|91|0)(?=\d{10}$)/, ''),
  allowed: /^(\+9?1?|\d*)$/,
  refused: 'Only digits',
  // someone typing 91 first must notice it: cutting off at ten digits would leave a wrong number that looks right
  max: (text) => (/^91[6-9]/.test(text) ? 12 : 10),
  tooLong: 'A mobile number has only 10 digits',
  check(text, done) {
    if (/^[0-5]/.test(text)) return 'A mobile number starts with 6, 7, 8 or 9'
    if (text.length > 10) return 'Enter only 10 digits, without 91 in front'
    return done && text.length < 10 ? 'Enter a 10-digit mobile number' : undefined
  },
  inputMode: 'tel',
}

const contact: Rule = {
  clean: (text) => separators(text).replace(/^\+91(?=\d)/, '').replace(/^(0091|91)(?=\d{10}$)/, ''),
  allowed: /^(\+9?1?|\d*)$/,
  refused: 'Only digits',
  max: (text) => (text.startsWith('0') ? 11 : 10),
  tooLong: 'A phone number has only 10 digits, with the area code',
  check: (text, done) => (done && !/^0?[1-9]\d{9}$/.test(text) ? 'Enter 10 digits; a landline needs its area code' : undefined),
  inputMode: 'tel',
}

const LETTERS = 'A-Za-zÀ-ÖØ-öø-ÿ'

const personName: Rule = {
  allowed: new RegExp(`^[${LETTERS} .'’/-]*$`),
  refused: "Only English letters, spaces and . ' - /",
  max: 150,
  check: (text, done) => (done && (text.match(new RegExp(`[${LETTERS}]`, 'g')) ?? []).length < 2 ? 'Enter the full name' : undefined),
}

const placeName: Rule = { allowed: new RegExp(`^[${LETTERS} .,'’()&/-]*$`), refused: 'Only English letters', max: 100 }

const email: Rule = {
  clean: (text) => text.replace(/\s/g, ''),
  allowed: /^[!-~]*$/,
  refused: 'Only English letters, digits and symbols',
  max: 150,
  check(text, done) {
    if (/@.*@/.test(text)) return 'An email address has only one @'
    return done && !/^[^@]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}$/.test(text) ? 'Enter an email address like name@example.com' : undefined
  },
  inputMode: 'email',
}

const pincode: Rule = {
  allowed: /^\d*$/,
  refused: 'Only digits',
  max: 6,
  tooLong: 'A PIN code has only 6 digits',
  check: (text, done) => (text.startsWith('0') ? 'A PIN code does not start with 0' : done && text.length < 6 ? 'Enter all 6 digits' : undefined),
  inputMode: 'numeric',
}

const registrationNo = (max: number): Rule => ({
  allowed: /^[A-Za-z0-9 ./()&-]*$/,
  refused: 'Only English letters, digits and . / ( ) & -',
  max,
  check: (text, done) => (done && !/\d/.test(text) ? 'A registration number contains digits' : undefined),
})

/** The text is taken, so that a long paste is not lost, but it cannot be saved. */
const printable = (max: number): Rule => ({ max, check: (text) => (isPrintable(text) ? undefined : NOT_PRINTABLE) })
const anyText = (max: number): Rule => ({ max })

const digits = (length: number): Rule => ({
  clean: (text) => text.replace(/\s/g, ''),
  allowed: /^\d*$/,
  refused: 'Only digits',
  max: length,
  tooLong: `The code has only ${length} digits`,
  check: (text, done) => (done && text.length < length ? `Enter all ${length} digits` : undefined),
  inputMode: 'numeric',
})

const number = (min: number, max: number, decimals = 0): Rule => ({
  allowed: decimals ? new RegExp(`^\\d*(\\.\\d{0,${decimals}})?$`) : /^\d*$/,
  refused: decimals ? `Only a number, with at most ${decimals} decimal${decimals === 1 ? '' : 's'}` : 'Only digits',
  max: String(max).length + (decimals && decimals + 1),
  tooLong: `Must be ${min} to ${max}`,
  check(text, done) {
    const n = Number(text)
    return n > max || (done && !(n >= min)) ? `Must be ${min} to ${max}` : undefined
  },
  inputMode: decimals ? 'decimal' : 'numeric',
})

const bloodPressure: Rule = {
  clean: (text) => text.replace(/\s/g, ''),
  allowed: /^\d{0,3}(\/\d{0,3})?$/,
  refused: 'Write it like 120/80',
  check(text, done) {
    const [upper, lower] = text.split('/').map(Number) as [number, number?]
    if (upper > 300) return 'The first number can be at most 300'
    if (!done) return undefined
    if (!/^\d{2,3}\/\d{2,3}$/.test(text)) return 'Write it like 120/80'
    return lower! < 20 || lower! >= upper ? 'The first number must be the larger one, like 120/80' : undefined
  },
}

const frequency: Rule = {
  clean: (text) => text.replace(/\s/g, '').toUpperCase(),
  allowed: /^[0-9½¼./A-Z-]*$/,
  refused: 'Like 1-0-1 or SOS',
  max: 20,
  check: (text, done) =>
    done && !/^([0-9½¼./]+(-[0-9½¼./]+){1,3}|SOS|OD|BD|TDS|QID|HS|STAT|WEEKLY)$/.test(text) ? 'Like 1-0-1 or SOS' : undefined,
}

/** 10 to 64, the server's limits for a new password. */
const newPassword: Rule = {
  allowed: /^[ -~]*$/,
  refused: 'Only English letters, digits and symbols',
  max: 64,
  check: (text, done) => (done && text.length < 10 ? 'At least 10 characters' : undefined),
}

/** An authenticator code or a recovery code. */
const signInCode: Rule = {
  allowed: /^[A-Za-z0-9 -]*$/,
  refused: 'Only letters and digits',
  max: 40,
  check: (text, done) => (done && text.replace(/[ -]/g, '').length < 6 ? 'The code has at least 6 characters' : undefined),
}

/** `today` moved by whole years. */
const yearsFromToday = (years: number) => `${Number(today().slice(0, 4)) + years}${today().slice(4)}`

export const oldestBirthDate = () => yearsFromToday(-120)
export const latestFollowUp = () => yearsFromToday(2)

const birthDate: Rule = {
  check(day, done) {
    if (day > today()) return 'Cannot be in the future'
    return done && day < oldestBirthDate() ? 'Check the year' : undefined
  },
}

/** A date saved earlier may be in the past by now. While a year is being typed it starts with zeros. */
const followUp = (saved: string): Rule => ({
  check(day, done) {
    if (day === saved) return undefined
    if (day > latestFollowUp()) return 'Must be within two years'
    return day < today() && (done || day > '1900') ? 'Cannot be in the past' : undefined
  },
})

export const rules = {
  mobile, contact, personName, placeName, email, pincode, bloodPressure, frequency, newPassword, signInCode, birthDate, followUp,
  registrationNo, printable, anyText, digits, number,
  fee: number(0, 100_000, 2),
  pulse: number(20, 300),
  tempF: number(80, 115, 1),
  weightKg: number(0.3, 400, 3),
  spo2: number(30, 100),
  days: number(1, 365),
  quantity: number(1, 10_000),
}
