import { BellRing, Building2, ChartColumn, LayoutDashboard, LoaderCircle, LogOut, MessageSquareText, RefreshCw, Settings, UsersRound, WifiOff, type LucideIcon } from 'lucide-react'
import { useEffect } from 'react'
import { Link, Navigate, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { logout, restoreSession } from '../api/client'
import { followOtherTabs, getSession, useSession } from '../api/session'
import type { Role } from '../api/types'
import { PatientSearchPage } from '../pages/PatientSearchPage'
import { Logo } from './Logo'
import { Avatar, Tile } from './ui'

const MENU: Record<Role, [path: string, label: string, icon: LucideIcon][]> = {
  SUPER_ADMIN: [['/clinics', 'Clinics', Building2]],
  CLINIC_ADMIN: [['/overview', 'Overview', LayoutDashboard], ['/staff', 'Staff', UsersRound], ['/messages', 'Messages', MessageSquareText], ['/clinic', 'Clinic', Settings]],
  DOCTOR: [['/', 'Patients', UsersRound], ['/reminders', 'Reminders', BellRing], ['/reports', 'Reports', ChartColumn]],
  RECEPTIONIST: [['/', 'Patients', UsersRound], ['/reminders', 'Reminders', BellRing]],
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

  if (session.status === 'loading') return <div className="center loading"><LoaderCircle className="spin" /><p role="status">Loading…</p></div>
  if (session.status === 'offline') {
    return (
      <div className="center">
        <Tile icon={WifiOff} />
        <p>Cannot reach the server. Check your internet connection.</p>
        <button type="button" onClick={() => void restoreSession()}><RefreshCw />Try again</button>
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
            <NavLink key={to} to={to} end={to === '/'} className={({ isActive }) => (isActive || (to === '/' && inPatients) ? 'active' : '')}><Icon />{label}</NavLink>
          ))}
        </nav>
        <div className="me">
          <Link to="/account" className="who">
            <Avatar name={user.fullName} />
            <span><strong>{user.fullName}</strong><small>{ROLE[user.role]}</small><span className="sr">account</span></span>
          </Link>
          <button type="button" className="ghost" onClick={logout}><LogOut /><span>Sign out</span></button>
        </div>
      </header>
      <main id="main" tabIndex={-1}><Outlet /></main>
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
