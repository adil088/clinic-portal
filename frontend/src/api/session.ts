import { useSyncExternalStore } from 'react'
import { IDLE_NOTICE, idleTooLong } from '../lib/idle'
import type { TokenResponse, UserInfo } from './types'

/**
 * The access token lives in memory only. The refresh token is in localStorage so that a reload or a
 * second tab stays signed in; the server accepts each one once and stores only its hash.
 */
const REFRESH_KEY = 'clinic-portal.refresh'

export type Session =
  | { status: 'loading' }
  | { status: 'offline' } // a stored login exists, but the server could not be reached
  | { status: 'signedOut'; notice?: string; userId?: string } // the notice is shown on the sign-in page; userId: who was signed in
  | { status: 'signedIn'; accessToken: string; user: UserInfo }

let session: Session = { status: 'loading' }
const listeners = new Set<() => void>()
const signOutListeners = new Set<() => void>()

export const getSession = () => session
export const storedRefreshToken = () => localStorage.getItem(REFRESH_KEY)

export function setSession(next: Session) {
  session = next
  listeners.forEach((l) => l())
}

export function signedIn(tokens: TokenResponse) {
  // another tab may have signed in as someone else: never show one user's screen with another's token
  const switched = session.status === 'signedIn' && session.user.id !== tokens.user.id
  localStorage.setItem(REFRESH_KEY, tokens.refreshToken)
  if (switched) {
    window.location.assign('/')
    return
  }
  setSession({ status: 'signedIn', accessToken: tokens.accessToken, user: tokens.user })
}

export function signedOut(notice?: string) {
  localStorage.removeItem(REFRESH_KEY)
  setSession({ status: 'signedOut', notice, userId: session.status === 'signedIn' ? session.user.id : undefined })
  signOutListeners.forEach((l) => l())
}

export function onSignOut(listener: () => void) {
  signOutListeners.add(listener)
}

/** Signing out in one tab signs out all of them. */
export function followOtherTabs() {
  window.addEventListener('storage', (e) => {
    if (e.key === REFRESH_KEY && e.newValue === null && session.status === 'signedIn') signedOut(idleTooLong() ? IDLE_NOTICE : undefined)
  })
}

export function useSession(): Session {
  return useSyncExternalStore((l) => {
    listeners.add(l)
    return () => listeners.delete(l)
  }, getSession)
}
