import { useEffect } from 'react'
import { Link, Navigate, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { logout, restoreSession } from '../api/client'
import { followOtherTabs, getSession, useSession } from '../api/session'
import { Alert } from './ui'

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
  const clinical = user.role === 'DOCTOR' || user.role === 'RECEPTIONIST'
  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand">Clinic Portal</Link>
        {clinical && (
          <nav>
            <NavLink to="/" end>Patients</NavLink>
            <NavLink to="/reminders">Reminders</NavLink>
            {user.role === 'DOCTOR' && <NavLink to="/reports">Reports</NavLink>}
          </nav>
        )}
        <span className="who">{user.fullName}</span>
        <button type="button" className="ghost" onClick={logout}>Sign out</button>
      </header>
      <main id="main" tabIndex={-1}>
        {clinical ? <Outlet /> : <Alert kind="warning">The admin screens are not built yet. Sign in as a doctor or receptionist to use the portal.</Alert>}
      </main>
      <ScrollRestoration />
    </>
  )
}

/** The server enforces this too; here it only avoids showing a page of errors. */
export function DoctorOnly() {
  const session = useSession()
  return session.status === 'signedIn' && session.user.role === 'DOCTOR' ? <Outlet /> : <Navigate to="/" replace />
}
