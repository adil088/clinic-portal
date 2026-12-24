import { useEffect } from 'react'
import { Link, Navigate, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { logout, restoreSession } from '../api/client'
import { followOtherTabs, getSession, useSession } from '../api/session'
import type { Role } from '../api/types'
import { PatientSearchPage } from '../pages/PatientSearchPage'

const MENU: Record<Role, [path: string, label: string][]> = {
  SUPER_ADMIN: [['/clinics', 'Clinics']],
  CLINIC_ADMIN: [['/overview', 'Overview'], ['/staff', 'Staff'], ['/messages', 'Messages'], ['/clinic', 'Clinic']],
  DOCTOR: [['/', 'Patients'], ['/reminders', 'Reminders'], ['/reports', 'Reports']],
  RECEPTIONIST: [['/', 'Patients'], ['/reminders', 'Reminders']],
}

followOtherTabs()
if (getSession().status === 'loading') void restoreSession()

export function AppLayout() {
  const session = useSession()
  const location = useLocation()
  useEffect(() => {
    document.getElementById('main')?.focus({ preventScroll: true })
  }, [location.pathname])

  if (session.status === 'loading') return <p className="center muted" role="status">Loading…</p>
  if (session.status === 'offline') {
    return (
      <div className="center">
        <p>Cannot reach the server. Check your internet connection.</p>
        <button type="button" onClick={() => void restoreSession()}>Try again</button>
      </div>
    )
  }
  if (session.status === 'signedOut') return <Navigate to="/login" replace state={{ from: location.pathname }} />

  const { user } = session
  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand">Clinic Portal</Link>
        <nav>{MENU[user.role].map(([to, label]) => <NavLink key={to} to={to} end={to === '/'}>{label}</NavLink>)}</nav>
        <Link to="/account" className="who" aria-label={`${user.fullName}, account`}>{user.fullName}</Link>
        <button type="button" className="ghost" onClick={logout}>Sign out</button>
      </header>
      <main id="main" tabIndex={-1}><Outlet /></main>
      <ScrollRestoration />
    </>
  )
}

/** The server enforces this too; here it only avoids showing a page of errors. */
export function Only({ roles }: { roles: Role[] }) {
  const session = useSession()
  return session.status === 'signedIn' && roles.includes(session.user.role) ? <Outlet /> : <Navigate to="/" replace />
}

export function Home() {
  const session = useSession()
  const role = session.status === 'signedIn' ? session.user.role : null
  if (role === 'SUPER_ADMIN') return <Navigate to="/clinics" replace />
  if (role === 'CLINIC_ADMIN') return <Navigate to="/overview" replace />
  return <PatientSearchPage />
}
