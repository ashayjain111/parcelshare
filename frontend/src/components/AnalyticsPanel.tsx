import { useQuery } from '@tanstack/react-query'
import { api, rupees } from '../lib'
import type { Analytics } from '../lib'
import { Card, Loading } from './ui'

function Bars({ data, label, color }: { data: { date: string; count: number }[]; label: string; color: string }) {
  const max = Math.max(1, ...data.map((d) => d.count))
  const total = data.reduce((s, d) => s + d.count, 0)
  return (
    <Card>
      <div className="flex items-baseline justify-between">
        <h3 className="font-semibold text-slate-900">{label}</h3>
        <span className="text-xs text-slate-500">last 14 days · {total} total</span>
      </div>
      <div className="mt-4 flex h-28 items-end gap-1" role="img" aria-label={`${label}, last 14 days`}>
        {data.map((d) => (
          <div key={d.date} className="flex h-full flex-1 items-end" title={`${d.date}: ${d.count}`}>
            <div className={`w-full rounded-t ${color}`} style={{ height: `${Math.max(d.count ? 8 : 2, (d.count / max) * 100)}%`, opacity: d.count ? 1 : 0.25 }} />
          </div>
        ))}
      </div>
    </Card>
  )
}

function Stat({ label, value, sub }: { label: string; value: string | number; sub?: string }) {
  return (
    <Card>
      <p className="font-display text-3xl font-semibold text-slate-900">{value}</p>
      <p className="text-sm text-slate-500">{label}</p>
      {sub && <p className="mt-1 text-xs text-slate-400">{sub}</p>}
    </Card>
  )
}

/** Growth, the delivery funnel, money and busiest routes. The numbers a marketplace is run by. */
export default function AnalyticsPanel() {
  const q = useQuery({ queryKey: ['admin', 'analytics'], queryFn: () => api<Analytics>('/admin/analytics') })
  if (q.isLoading) return <Loading />
  if (!q.data) return null
  const a = q.data
  return (
    <div className="mt-6 space-y-4">
      <h2 className="font-display text-xl font-semibold text-slate-900">Marketplace health</h2>
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <Stat label="Users" value={a.users} sub={`${a.travellers} verified travellers`} />
        <Stat label="Open trips" value={a.openTrips} />
        <Stat label="Open parcels" value={a.openParcels} />
        <Stat label="Bookings" value={a.funnel.requested} sub={`${a.funnel.delivered} delivered`} />
      </div>
      <div className="grid gap-3 md:grid-cols-2">
        <Bars data={a.signups} label="Sign-ups" color="bg-blue-500" />
        <Bars data={a.bookings} label="Bookings" color="bg-emerald-500" />
      </div>
      <div className="grid gap-3 md:grid-cols-2">
        <Card>
          <h3 className="mb-3 font-semibold text-slate-900">Delivery funnel</h3>
          {[
            ['Requested', a.funnel.requested, 100],
            ['Accepted by traveller', a.funnel.accepted, a.funnel.acceptRatePercent],
            ['Delivered', a.funnel.delivered, a.funnel.requested ? Math.round((a.funnel.delivered * 1000) / a.funnel.requested) / 10 : 0],
          ].map(([name, n, pct]) => (
            <div key={String(name)} className="mb-3 last:mb-0">
              <div className="flex justify-between text-sm"><span className="text-slate-700">{name}</span><span className="tabular-nums text-slate-900">{n} <span className="text-slate-400">({pct}%)</span></span></div>
              <div className="mt-1 h-2 overflow-hidden rounded-full bg-slate-900/10"><div className="h-full rounded-full bg-gradient-to-r from-indigo-500 to-cyan-400" style={{ width: `${pct}%` }} /></div>
            </div>
          ))}
          <p className="mt-3 text-xs text-slate-500">{a.funnel.disputed} currently disputed</p>
        </Card>
        <Card>
          <h3 className="mb-3 font-semibold text-slate-900">Money (demo gateway)</h3>
          <dl className="space-y-2 text-sm">
            {[['Held in escrow', a.money.heldPaise], ['Released to travellers', a.money.releasedPaise], ['Refunded', a.money.refundedPaise], ['Commission earned', a.money.commissionEarnedPaise]].map(([k, v]) => (
              <div key={String(k)} className="flex justify-between"><dt className="text-slate-600">{k}</dt><dd className="font-medium tabular-nums text-slate-900">{rupees(Number(v))}</dd></div>
            ))}
          </dl>
        </Card>
      </div>
      <Card>
        <h3 className="mb-3 font-semibold text-slate-900">Busiest routes</h3>
        {!a.topRoutes.length ? <p className="text-sm text-slate-500">No bookings yet.</p> : (
          <ol className="space-y-2 text-sm">
            {a.topRoutes.map((r, i) => (
              <li key={`${r.from}-${r.to}`} className="flex justify-between"><span className="text-slate-800">{i + 1}. {r.from} → {r.to}</span><span className="tabular-nums text-slate-500">{r.bookings} bookings</span></li>
            ))}
          </ol>
        )}
      </Card>
    </div>
  )
}
