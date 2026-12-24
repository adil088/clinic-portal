import { BellRing, FileText, ShieldCheck } from 'lucide-react'
import type { ReactNode } from 'react'
import { Logo } from './Logo'
import { Tile } from './ui'

const POINTS = [
  { icon: FileText, title: 'Clear prescriptions', text: 'Printed neatly, or sent to the patient on WhatsApp.' },
  { icon: BellRing, title: 'Follow-ups on time', text: 'Patients are reminded before their medicines run out.' },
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
      </aside>
      <main>
        <div className="brand"><Logo /></div>
        {children}
      </main>
    </div>
  )
}
