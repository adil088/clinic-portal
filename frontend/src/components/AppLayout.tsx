import { useEffect } from 'react'
import { Link, Navigate, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { logout, restoreSession } from '../api/client'
import { followOtherTabs, getSession, useSession } from '../api/session'
import type { Role } from '../api/types'
import { PatientSearchPage } from '../pages/PatientSearchPage'
import { Bell, Building, ChartBar, ChatText, Dashboard, Gear, People, Refresh, SignOut, Spinner, WifiSlash, type Icon } from './icons'
import { IdleGuard } from './IdleGuard'
import { Logo } from './Logo'
import { Avatar, Tile } from './ui'

const MENU: Record<Role, [path: string, label: string, icon: Icon][]> = {
  SUPER_ADMIN: [['/clinics', 'Clinics', Building]],
  CLINIC_ADMIN: [['/overview', 'Overview', Dashboard], ['/staff', 'Staff', People], ['/messages', 'Messages', ChatText], ['/clinic', 'Clinic', Gear]],
  DOCTOR: [['/', 'Patients', People], ['/reminders', 'Reminders', Bell], ['/reports', 'Reports', ChartBar]],
  RECEPTIONIST: [['/', 'Patients', People], ['/reminders', 'Reminders', Bell]],
}
const ROLE: Record<Role, string> = { SUPER_ADMIN: 'Super admin', CLINIC_ADMIN: 'Clinic admin', DOCTOR: 'Doctor', RECEPTIONIST: 'Receptionist' }

followOtherTabs()
if (getSession().status === 'loading') void restoreSession()

export function AppLayout() {
  const session = useSession()
  const location = useLocation()
  useEffect(() => {
    document.getElementById('main')?.focus({ preventScroll: true })
  }, [location.pathname])

  if (session.status === 'loading') return <div className="center loading"><Spinner className="spin" /><p role="status">Loading…</p></div>
  if (session.status === 'offline') {
    return (
      <div className="center">
        <Tile icon={WifiSlash} />
        <p>Cannot reach the server. Check your internet connection.</p>
        <button type="button" onClick={() => void restoreSession()}><Refresh />Try again</button>
      </div>
    )
  }
  if (session.status === 'signedOut') return <Navigate to="/login" replace state={{ from: location.pathname, userId: session.userId }} />

  const { user } = session
  // a patient and a visit belong to the first page of the menu
  const inPatients = /^\/(patients|visits)\//.test(location.pathname)
  return (
    <div className="shell">
      <a className="skip" href="#main">Skip to content</a>
      <header className="sidebar">
        <Link to="/" className="brand"><Logo /></Link>
        <nav aria-label="Main menu">
          {MENU[user.role].map(([to, label, Icon]) => (
            <NavLink key={to} to={to} end={to === '/'} className={({ isActive }) => (isActive || (to === '/' && inPatients) ? 'active' : '')}>{({ isActive }) => <><Icon weight={isActive || (to === '/' && inPatients) ? 'fill' : undefined} />{label}</>}</NavLink>
          ))}
        </nav>
        <div className="me">
          <Link to="/account" className="who">
            <Avatar name={user.fullName} />
            <span><strong>{user.fullName}</strong><small>{ROLE[user.role]}</small><span className="sr">account</span></span>
          </Link>
          <button type="button" className="ghost" onClick={logout}><SignOut /><span>Sign out</span></button>
        </div>
      </header>
      <main id="main" tabIndex={-1}><Outlet /></main>
      <IdleGuard />
      <ScrollRestoration />
    </div>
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
