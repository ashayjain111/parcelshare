import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { api, timeAgo } from '../lib'
import type { ChatMessage } from '../lib'
import { toast } from './Toast'
import { Button, Card } from './ui'

/** The conversation between the sender and the traveller of one booking. Polls gently while it is on screen. */
export default function ChatPanel({ bookingId, closed }: { bookingId: number; closed: boolean }) {
  const qc = useQueryClient()
  const [text, setText] = useState('')
  const box = useRef<HTMLDivElement>(null)
  const messages = useQuery({
    queryKey: ['messages', bookingId],
    queryFn: () => api<ChatMessage[]>(`/bookings/${bookingId}/messages`),
    refetchInterval: 5000,
  })
  const send = useMutation({
    mutationFn: (body: string) => api<ChatMessage>(`/bookings/${bookingId}/messages`, { body: { body } }),
    onSuccess: () => {
      setText('')
      void qc.invalidateQueries({ queryKey: ['messages', bookingId] })
      void qc.invalidateQueries({ queryKey: ['unread'] })
    },
    onError: (e) => toast(e instanceof Error ? e.message : 'Could not send', 'err'),
  })

  const count = messages.data?.length ?? 0
  useEffect(() => {
    if (box.current) box.current.scrollTop = box.current.scrollHeight
  }, [count])

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const body = text.trim()
    if (body && !send.isPending) send.mutate(body)
  }

  return (
    <Card className="md:col-span-2">
      <div className="mb-3 flex items-center justify-between">
        <h3 className="font-semibold">Messages</h3>
        <span className="text-xs text-slate-500">Only you two can see this</span>
      </div>
      <div ref={box} className="mb-3 max-h-72 space-y-2 overflow-y-auto pr-1" aria-live="polite">
        {!messages.data?.length && <p className="py-6 text-center text-sm text-slate-500">{closed ? 'No messages.' : 'Say hello and agree where and when to meet.'}</p>}
        {messages.data?.map((m) => (
          <div key={m.id} className={`flex ${m.mine ? 'justify-end' : 'justify-start'}`}>
            <div className={`max-w-[80%] rounded-2xl px-3.5 py-2 text-sm ${m.mine ? 'rounded-br-md bg-gradient-to-r from-indigo-500 to-cyan-400 text-white' : 'rounded-bl-md border border-slate-900/10 bg-white/70 text-slate-800'}`}>
              {!m.mine && <p className="text-[11px] font-semibold text-indigo-600">{m.senderName}</p>}
              <p className="whitespace-pre-wrap break-words">{m.body}</p>
              <p className={`mt-0.5 text-[10px] ${m.mine ? 'text-white/80' : 'text-slate-400'}`}>{timeAgo(m.createdAt)}{m.mine && (m.read ? ' · seen' : '')}</p>
            </div>
          </div>
        ))}
      </div>
      {closed ? (
        <p className="text-xs text-slate-500">This booking is closed, so new messages are off.</p>
      ) : (
        <form onSubmit={submit} className="flex gap-2">
          <input value={text} onChange={(e) => setText(e.target.value)} maxLength={1000} placeholder="Write a message" aria-label="Message" />
          <Button type="submit" disabled={!text.trim() || send.isPending}>Send</Button>
        </form>
      )}
      <p className="mt-2 text-[11px] text-slate-400">Never share OTPs or codes in chat, and never pay outside ParcelShare.</p>
    </Card>
  )
}
