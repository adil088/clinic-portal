import { useSession } from '../api/session'
import type { PatientChannel } from '../api/types'

/** How the clinic reaches its patients, in the words of the screens. */
const WORDS = {
  EMAIL: { by: 'by email', messages: 'emails', Messages: 'Emails' },
  WHATSAPP: { by: 'on WhatsApp', messages: 'WhatsApp messages', Messages: 'WhatsApp messages' },
} satisfies Record<PatientChannel, object>

export function usePatientChannel() {
  const session = useSession()
  const channel = (session.status === 'signedIn' && session.user.patientChannel) || 'EMAIL'
  return { channel, isEmail: channel === 'EMAIL', ...WORDS[channel] }
}
