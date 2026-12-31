import { createHmac } from 'node:crypto'
import { expect, type APIRequestContext } from '@playwright/test'

export const PASSWORD = 'ChangeMe#12345'
export const API = 'http://localhost:18080/api/v1'

/** The tests name their accounts after the role. */
export const roleOf = (email: string) =>
  email === 'admin@medconnect.local' ? 'super-admin' : /^(admin|neha)-/.test(email) ? 'clinic-admin' : /^(desk|front)-/.test(email) ? 'receptionist' : 'doctor'

/** What an authenticator app shows. Each code works once, so a second sign-in uses the next one. */
export function appCode(secret: string, stepsAhead = 0) {
  const bits = [...secret.replace(/\s/g, '')].map((c) => 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'.indexOf(c).toString(2).padStart(5, '0')).join('')
  const key = Buffer.from(bits.match(/.{8}/g)!.map((b) => parseInt(b, 2)))
  const step = Buffer.alloc(8)
  step.writeBigInt64BE(BigInt(Math.floor(Date.now() / 30_000) + stepsAhead))
  const hash = createHmac('sha1', key).update(step).digest()
  return String((hash.readUInt32BE(hash.at(-1)! & 15) & 0x7fffffff) % 1_000_000).padStart(6, '0')
}

export async function call(request: APIRequestContext, method: 'POST', path: string, data: object, token?: string) {
  const response = await request.fetch(API + path, { method, data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  return (await response.json()).data
}

/** First sign-in of an admin. */
export async function setUpAdmin(request: APIRequestContext, email: string) {
  const { challenge, setup } = await call(request, 'POST', `/auth/login/${roleOf(email)}`, { email, password: PASSWORD })
  const done = await call(request, 'POST', '/auth/login/verify', { challenge, code: appCode(setup.secret) })
  return { token: done.session.accessToken as string, secret: setup.secret as string, recoveryCodes: done.recoveryCodes as string[] }
}
