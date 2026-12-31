import type { Role } from '../api/types'

export const roleLabel: Record<Role, string> = {
  DOCTOR: 'Doctor', RECEPTIONIST: 'Receptionist', CLINIC_ADMIN: 'Clinic admin', SUPER_ADMIN: 'Super admin',
}

/** Last part of the address of a role's sign-in, on the page and on the server. */
export const rolePath: Record<Role, string> = {
  DOCTOR: 'doctor', RECEPTIONIST: 'receptionist', CLINIC_ADMIN: 'clinic-admin', SUPER_ADMIN: 'super-admin',
}

export const ROLES = Object.keys(rolePath) as Role[]
export const roleOfPath = (path: string | undefined) => ROLES.find((role) => rolePath[role] === path)

/** Who signed in last on this device, so that the choice comes up only once. */
const LAST_KEY = 'clinic-portal.role'
export const rememberRole = (role: Role) => localStorage.setItem(LAST_KEY, role)
export const lastRole = () => ROLES.find((role) => role === localStorage.getItem(LAST_KEY))
