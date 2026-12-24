import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, errorMessage } from '../api/client'
import type { Message, MessageStatus, Page } from '../api/types'
import { Alert, Field, Pager, QueryState } from '../components/ui'
import { formatDateTime } from '../lib/format'

const STATUS: Record<MessageStatus, string> = {
  FAILED: 'Failed', SKIPPED: 'Not sent', PENDING: 'Waiting', SENDING: 'Sending', SENT: 'Sent', DELIVERED: 'Delivered', READ: 'Read',
}
const CHANNEL = { WHATSAPP: 'WhatsApp', SMS: 'SMS', EMAIL: 'Email' }
const TEMPLATE: Record<string, string> = {
  PRESCRIPTION_SHARED: 'Prescription', PRESCRIPTION_REVISED: 'Changed prescription', FOLLOW_UP_REMINDER: 'Follow-up reminder',
  FOLLOW_UP_VISIT: 'Follow-up reminder', REPORT_READY: 'Monthly report',
}
const REASON: Record<string, string> = {
  NO_CONSENT: 'The patient has not agreed to these messages', CHANNEL_DISABLED: 'Turned off in the clinic settings',
  CLINIC_SUSPENDED: 'The clinic account is suspended',
}
const reason = (m: Message) => m.errorCode && (REASON[m.errorCode] ?? `${m.errorMessage ?? 'The message could not be delivered'} (${m.errorCode})`)

export function MessagesPage() {
  const [status, setStatus] = useState<MessageStatus | ''>('FAILED')
  const [page, setPage] = useState(0)
  const query = useQuery({
    queryKey: ['messages', status, page],
    queryFn: () => api.get<Page<Message>>(`/notifications?page=${page}&size=20${status && `&status=${status}`}`),
    refetchInterval: 10_000, // messages move on in the background
  })
  return (
    <>
      <h1>Messages</h1>
      <p className="muted">What was sent to patients and doctors. The text and most of the number are hidden for privacy.</p>
      <div className="filters">
        <Field label="Show">
          {(p) => (
            <select {...p} value={status} onChange={(e) => { setStatus(e.target.value as MessageStatus | ''); setPage(0) }}>
              {Object.entries(STATUS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              <option value="">All</option>
            </select>
          )}
        </Field>
      </div>
      <QueryState query={query} />
      {query.data?.items.length === 0 && <p className="muted" role="status">{status === 'FAILED' ? 'No failed messages.' : 'No messages here.'}</p>}
      {!!query.data?.items.length && <ul className="list">{query.data.items.map((m) => <MessageRow key={m.id} message={m} />)}</ul>}
      {query.data && <Pager page={page} totalPages={query.data.totalPages} onChange={setPage} previous="Newer" next="Older" />}
    </>
  )
}

function MessageRow({ message: m }: { message: Message }) {
  const queryClient = useQueryClient()
  const resend = useMutation({
    mutationFn: () => api.post<Message>(`/notifications/${m.id}/resend`),
    onSuccess: (result) => {
      // a message that is skipped again stays in the list, with the reason next to it
      if (result.status !== 'SKIPPED') void queryClient.invalidateQueries({ queryKey: ['messages'] })
    },
  })
  const result = resend.data
  return (
    <li className="entry">
      <div>
        <span><strong>{TEMPLATE[m.template] ?? m.template}</strong> <span className="muted">to {m.recipient}, {CHANNEL[m.channel]}</span></span>
        <span className="muted">{STATUS[m.status]} · {formatDateTime(m.createdAt)}</span>
        {reason(m) && <span>{reason(m)}</span>}
      </div>
      {(m.status === 'FAILED' || m.status === 'SKIPPED') && (
        <button type="button" className="link" disabled={resend.isPending} onClick={() => resend.mutate()}>Send again</button>
      )}
      {resend.error && <div className="below"><Alert>{errorMessage(resend.error)}</Alert></div>}
      {result?.status === 'SKIPPED' && <div className="below"><Alert kind="warning">Still not sent. {reason(result)}.</Alert></div>}
    </li>
  )
}
