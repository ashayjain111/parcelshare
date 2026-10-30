import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { api } from '../lib'
import type { RouteAlert } from '../lib'
import { toast } from './Toast'
import { Button, Card, Empty } from './ui'

/** The routes a person has asked to be told about (managed from the profile page). */
export default function RouteAlerts() {
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['alerts'], queryFn: () => api<RouteAlert[]>('/alerts') })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/alerts/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['alerts'] })
      toast('Alert removed')
    },
  })
  return (
    <Card>
      <h2 className="font-display text-lg font-semibold text-slate-900">Route alerts</h2>
      <p className="mt-1 text-sm text-slate-600">We tell you when a traveller posts a trip on a route you care about.</p>
      {!q.data?.length ? (
        <div className="mt-3"><Empty>No alerts yet. <Link to="/find" className="text-indigo-600">Search a route</Link> and tap “Alert me”.</Empty></div>
      ) : (
        <ul className="mt-3 space-y-2">
          {q.data.map((a) => (
            <li key={a.id} className="flex items-center justify-between rounded-xl border border-slate-900/10 bg-white/50 px-3.5 py-2.5 text-sm">
              <Link to={`/find?from=${a.origin.id}&to=${a.destination.id}`} className="font-medium text-slate-900 hover:underline">{a.origin.name} → {a.destination.name}</Link>
              <Button variant="ghost" onClick={() => remove.mutate(a.id)} disabled={remove.isPending}>Remove</Button>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}
