import { beforeEach, expect, test, vi } from 'vitest'

const storage = new Map<string, string>()
vi.stubGlobal('localStorage', {
  getItem: (k: string) => storage.get(k) ?? null,
  setItem: (k: string, v: string) => storage.set(k, v),
  removeItem: (k: string) => storage.delete(k),
})
vi.stubGlobal('navigator', {}) // no Web Locks: covers the in-page fallback

const { api, login, logout, restoreSession } = await import('./client')
const { getSession } = await import('./session')
const { IDLE_LIMIT_MS, idleFor, markActive } = await import('../lib/idle')

const user = { id: 'u1', fullName: 'Dr Rao', role: 'DOCTOR', clinicId: 'c1', doctorId: 'd1' }
const reply = (status: number, data: unknown) =>
  new Response(JSON.stringify({ success: status < 400, data, error: status < 400 ? null : { code: 'X', message: 'no' } }), {
    status,
  })
const tokens = (n: number) => reply(200, { accessToken: `a${n}`, refreshToken: `r${n}`, expiresInSeconds: 900, user })

let refreshes: string[]
let valid: string

/** A server that, like the real one, accepts each refresh token once. */
function server(url: string, init: RequestInit) {
  if (url.endsWith('/auth/login/doctor')) return tokens(1)
  if (url.endsWith('/auth/refresh')) {
    const { refreshToken } = JSON.parse(init.body as string)
    if (refreshes.includes(refreshToken)) return reply(401, null)
    refreshes.push(refreshToken)
    valid = 'a2'
    return tokens(2)
  }
  const token = (init.headers as Record<string, string>).Authorization
  return token === `Bearer ${valid}` ? reply(200, 'ok') : reply(401, null)
}

beforeEach(async () => {
  storage.clear()
  refreshes = []
  valid = 'a1'
  vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit) => server(url, init)))
  await login('DOCTOR', 'a@b.c', 'pw')
})

test('parallel requests with an expired token refresh only once', async () => {
  valid = 'none'
  await expect(Promise.all([api.get('/1'), api.get('/2'), api.get('/3')])).resolves.toEqual(['ok', 'ok', 'ok'])
  expect(refreshes).toEqual(['r1'])
})

test('a rejected refresh token signs out', async () => {
  valid = 'none'
  refreshes = ['r1']
  await expect(api.get('/1')).rejects.toThrow()
  expect(getSession().status).toBe('signedOut')
  expect(storage.has('clinic-portal.refresh')).toBe(false)
})

test('losing the network keeps the login', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => Promise.reject(new TypeError('offline'))))
  await restoreSession()
  expect(getSession().status).toBe('offline')
  expect(storage.has('clinic-portal.refresh')).toBe(true)
})

test('an admin is not signed in by the password alone', async () => {
  logout()
  const challenge = { challenge: 'c1', setup: null }
  vi.stubGlobal('fetch', vi.fn(async () => reply(200, challenge)))
  await expect(login('CLINIC_ADMIN', 'a@b.c', 'pw')).resolves.toEqual(challenge)
  expect(getSession().status).toBe('signedOut')
  expect(storage.has('clinic-portal.refresh')).toBe(false)
})

test('after 10 minutes without activity the login is ended, not renewed', async () => {
  valid = 'none' // the access token has expired and a background question comes in
  markActive(Date.now() - IDLE_LIMIT_MS)
  await expect(api.get('/1')).rejects.toThrow('Please sign in again')
  expect(refreshes).toEqual([])
  expect(getSession()).toMatchObject({ status: 'signedOut', notice: expect.stringContaining('10 minutes') })
  expect(vi.mocked(fetch).mock.calls.at(-1)).toMatchObject(['/api/v1/auth/logout', { body: '{"refreshToken":"r1"}' }])
})

test('opening the portal again soon goes on, later it asks for the password', async () => {
  markActive(Date.now() - IDLE_LIMIT_MS + 5000)
  await restoreSession()
  expect(getSession().status).toBe('signedIn')
  expect(idleFor()).toBeLessThan(1000)
  markActive(Date.now() - IDLE_LIMIT_MS)
  await restoreSession()
  expect(getSession()).toMatchObject({ status: 'signedOut', notice: expect.stringContaining('10 minutes') })
  await restoreSession() // a reload of the sign-in page
  expect(getSession()).toEqual({ status: 'signedOut', notice: undefined, userId: undefined })
})

test('renewing in the background is not activity', async () => {
  markActive(Date.now() - 60_000)
  valid = 'none'
  await api.get('/1')
  expect(idleFor()).toBeGreaterThanOrEqual(60_000)
})
