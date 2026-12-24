import { execFileSync } from 'node:child_process'
import { request } from '@playwright/test'
import { setUpAdmin } from './twoStep'

/** All tests share one super admin, whose codes work once: it is set up here and the tests get its token. */
export default async function globalSetup() {
  // an earlier run against the same throwaway backend has set it up already
  execFileSync('docker', ['exec', 'clinic-portal-e2e-postgres-1', 'psql', '-U', 'medconnect', '-c',
    "DELETE FROM recovery_code WHERE user_id IN (SELECT id FROM app_user WHERE role = 'SUPER_ADMIN'); UPDATE app_user SET totp_secret = NULL WHERE role = 'SUPER_ADMIN'"])
  const context = await request.newContext()
  const { token, recoveryCodes } = await setUpAdmin(context, 'admin@medconnect.local')
  process.env.ROOT_TOKEN = token
  process.env.ROOT_CODES = recoveryCodes.join(' ')
  await context.dispose()
}
