/** Trimmed fields of a form; empty ones are null, as the server expects. */
export function texts(form: FormData): Record<string, string | null> {
  return Object.fromEntries([...form].map(([key, value]) => [key, typeof value === 'string' ? value.trim() || null : null]))
}

/** Without letters and digits that are easily confused when read out. */
const LETTERS = 'abcdefghjkmnpqrstuvwxyz23456789'

/** About 59 random bits, like "k7mw-3hzp-9tqa". */
export function suggestPassword() {
  const pick = () => {
    for (;;) {
      const n = crypto.getRandomValues(new Uint8Array(1))[0]!
      if (n < 248) return LETTERS[n % 31] // 248 = 8 * 31, so every letter is equally likely
    }
  }
  return Array.from({ length: 3 }, () => Array.from({ length: 4 }, pick).join('')).join('-')
}
