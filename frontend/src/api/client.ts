import { IDLE_NOTICE, idleTooLong, markActive } from '../lib/idle'
import { rememberRole, rolePath } from '../lib/roles'
import { getSession, setSession, signedIn, signedOut, storedRefreshToken } from './session'
import type { Role, TokenResponse, TwoStepChallenge, TwoStepResult } from './types'

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message)
  }
}

export const errorMessage = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong. Try again.')

interface Envelope<T> {
  success: boolean
  data: T
  error: { code: string; message: string } | null
}

async function fetchApi(method: string, path: string, body?: unknown, token?: string): Promise<Response> {
  try {
    return await fetch(`/api/v1${path}`, {
      method,
      headers: {
        // for a file upload the browser sets the type itself
        ...(body === undefined || body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body === undefined || body instanceof FormData ? body : JSON.stringify(body),
      cache: 'no-store',
    })
  } catch {
    throw new ApiError(0, 'NETWORK', 'Cannot reach the server. Check your internet connection.')
  }
}

async function readJson<T>(response: Response): Promise<T> {
  const envelope = (await response.json().catch(() => null)) as Envelope<T> | null
  if (!response.ok || !envelope?.success) {
    throw new ApiError(
      response.status,
      envelope?.error?.code ?? 'UNKNOWN',
      envelope?.error?.message ?? 'The server is not available right now. Try again in a minute.',
    )
  }
  return envelope.data
}

async function readFile(response: Response): Promise<Blob> {
  if (!response.ok) return readJson(response) // always throws: errors come as JSON
  return response.blob()
}

const send = async <T>(method: string, path: string, body?: unknown) => readJson<T>(await fetchApi(method, path, body))

/**
 * A refresh token works once; using it again more than a few seconds later ends the session. So refreshing is serialised, across
 * tabs too, and whoever waited first checks whether the work is already done.
 */
let queue: Promise<unknown> = Promise.resolve()

function exclusively<T>(work: () => Promise<T>): Promise<T> {
  if (navigator.locks) return navigator.locks.request('clinic-portal.refresh', work) as Promise<T>
  const run = queue.then(work) // plain http on a local network has no Web Locks
  queue = run.catch(() => undefined)
  return run
}

/** When this tab last got new tokens, or last tried to while the person was active. */
let renewedAt = 0
const RENEW_AFTER_MS = 5 * 60_000

function refresh(staleToken: string | null): Promise<void> {
  return exclusively(async () => {
    const current = getSession()
    if (current.status === 'signedIn' && current.accessToken !== staleToken) return
    const refreshToken = storedRefreshToken()
    if (!refreshToken) {
      signedOut()
      return
    }
    // Questions asked in the background must not keep the login of somebody who left alive. Only with a login:
    // otherwise every reload of the sign-in page would say again that it was ended.
    if (idleTooLong()) {
      signOutIdle()
      return
    }
    try {
      signedIn(await send<TokenResponse>('POST', '/auth/refresh', { refreshToken }))
      renewedAt = Date.now()
    } catch (e) {
      // only a clear "no" ends the session; a network problem must not sign the doctor out
      if (e instanceof ApiError && (e.status === 401 || e.status === 403)) signedOut()
      throw e
    }
  })
}

async function request<T>(method: string, path: string, read: (r: Response) => Promise<T>, body?: unknown): Promise<T> {
  const session = getSession()
  const token = session.status === 'signedIn' ? session.accessToken : null
  try {
    return await read(await fetchApi(method, path, body, token ?? undefined))
  } catch (e) {
    if (!(e instanceof ApiError) || e.status !== 401 || !token) throw e
  }
  await refresh(token)
  const renewed = getSession()
  if (renewed.status !== 'signedIn') throw new ApiError(401, 'UNAUTHORIZED', 'Please sign in again.')
  return read(await fetchApi(method, path, body, renewed.accessToken))
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path, readJson),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, readJson, body),
  put: <T>(path: string, body: unknown) => request<T>('PUT', path, readJson, body),
  patch: <T>(path: string, body: unknown) => request<T>('PATCH', path, readJson, body),
  file: (path: string) => request('GET', path, readFile),
}

/**
 * Called while the person is active. The server ends a login that is not renewed for 30 minutes, and someone
 * may write a long visit without anything being sent.
 */
export function keepFresh() {
  const session = getSession()
  if (session.status !== 'signedIn' || Date.now() - renewedAt < RENEW_AFTER_MS) return
  renewedAt = Date.now() // without a connection it is tried again later, not at every key
  void refresh(session.accessToken).catch(() => undefined)
}

/** After the password, and for admins the code, were right. */
export function startSession(tokens: TokenResponse) {
  markActive()
  rememberRole(tokens.user.role)
  renewedAt = Date.now()
  signedIn(tokens)
}

/** Signs in, or answers the challenge that an admin has to pass first. */
export async function login(role: Role, email: string, password: string): Promise<TwoStepChallenge | null> {
  const reply = await send<TokenResponse | TwoStepChallenge>('POST', `/auth/login/${rolePath[role]}`, { email, password })
  if ('challenge' in reply) return reply
  startSession(reply)
  return null
}

export const verifyTwoStep = (challenge: string, code: string) =>
  send<TwoStepResult>('POST', '/auth/login/verify', { challenge, code })

/** Restores the login after a page load. */
export async function restoreSession() {
  setSession({ status: 'loading' })
  try {
    await refresh(null)
    if (getSession().status === 'signedIn') markActive() // opening the portal is activity
  } catch {
    if (getSession().status === 'loading') setSession({ status: 'offline' })
  }
}

export const logout = () => endSession()
export const signOutIdle = () => endSession(IDLE_NOTICE)

/** The server cancels the tokens of this login, so signing in again always starts with new ones. */
function endSession(notice?: string) {
  const refreshToken = storedRefreshToken()
  signedOut(notice)
  if (refreshToken) void send('POST', '/auth/logout', { refreshToken }).catch(() => undefined)
}
