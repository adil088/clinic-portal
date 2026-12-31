import type { ReactNode } from 'react'
import { Bell, Prescription, ShieldCheck } from './icons'
import { Logo } from './Logo'
import { Tile } from './ui'

const POINTS = [
  { icon: Prescription, title: 'Clear prescriptions', text: 'Printed neatly, or sent to the patient by email.' },
  { icon: Bell, title: 'Follow-ups on time', text: 'Patients are reminded before their medicines run out.' },
  { icon: ShieldCheck, title: 'Private by design', text: 'Every clinic sees only its own patients.' },
]

/** Around everything that comes before the portal opens. */
export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="auth">
      <aside>
        <div className="brand"><Logo /></div>
        <div>
          <h2>Better care starts with a well-run clinic.</h2>
          <ul>{POINTS.map(({ icon, title, text }) => <li key={title}><Tile icon={icon} /><div><strong>{title}</strong>{text}</div></li>)}</ul>
        </div>
        <span />
        {/* a heartbeat, as in the logo */}
        <svg className="trace" viewBox="0 0 600 120" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><path d="M0 70h150l14-16 14 16h22l10 14 20-76 22 104 16-42h28l16-22 18 22h270" /></svg>
      </aside>
      <main>
        <div className="brand"><Logo /></div>
        {children}
      </main>
    </div>
  )
}
