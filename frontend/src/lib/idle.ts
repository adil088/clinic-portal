/** Someone who walks away from the computer is signed out, so that nobody else can read on. */
export const IDLE_LIMIT_MS = 10 * 60_000
export const IDLE_WARNING_MS = 60_000
export const IDLE_NOTICE = 'You were signed out after 10 minutes without activity. Sign in again.'

/** In localStorage, because all tabs count as one and closing the browser must not stop the clock. */
const ACTIVE_KEY = 'clinic-portal.active'

export function markActive(now = Date.now()) {
  localStorage.setItem(ACTIVE_KEY, String(now))
}

export function idleFor(now = Date.now()) {
  const last = Number(localStorage.getItem(ACTIVE_KEY))
  // nothing recorded yet, or the computer's clock was set back: start counting now
  if (!last || last > now) {
    markActive(now)
    return 0
  }
  return now - last
}

export const idleTooLong = () => idleFor() >= IDLE_LIMIT_MS
