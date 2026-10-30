import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import { Card, Empty, ErrorBox, Loading } from '../components/ui'
import { api, dateOnly, dateTime, kg, rupees } from '../lib'
import type { PublicProfile as Profile } from '../lib'

/** What anyone can see about a person: a short name, how trusted they are, reviews and upcoming trips. */
export default function PublicProfile() {
  const { id } = useParams()
  const q = useQuery({ queryKey: ['public-profile', id], queryFn: () => api<Profile>(`/public/users/${id}`) })
  if (q.isLoading) return <Loading />
  if (q.error || !q.data) return <ErrorBox error={q.error} />
  const p = q.data
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <Card className="flex flex-wrap items-center gap-5">
        <span className="grid h-20 w-20 place-items-center rounded-2xl bg-gradient-to-br from-indigo-500 to-cyan-400 font-display text-3xl font-semibold text-white">{p.displayName[0]}</span>
        <div className="min-w-0 flex-1">
          <h1 className="font-display text-3xl font-semibold tracking-tight text-slate-900">{p.displayName}</h1>
          <p className="mt-1 text-sm text-slate-500">Member since {dateOnly(p.memberSince)}</p>
          <div className="mt-2 flex flex-wrap gap-2 text-xs font-medium">
            {p.verifiedTraveller && <span className="rounded-full bg-emerald-500/15 px-2.5 py-1 text-emerald-700">✓ Verified traveller</span>}
            {p.identityVerified && <span className="rounded-full bg-blue-500/15 px-2.5 py-1 text-blue-700">✓ Government ID checked</span>}
          </div>
        </div>
      </Card>

      <div className="grid grid-cols-3 gap-3 text-center">
        <Card><p className="font-display text-3xl font-semibold text-slate-900">{p.ratingCount ? p.ratingAvg.toFixed(1) : '–'}</p><p className="text-xs text-slate-500">rating ({p.ratingCount})</p></Card>
        <Card><p className="font-display text-3xl font-semibold text-slate-900">{p.completedDeliveries}</p><p className="text-xs text-slate-500">deliveries</p></Card>
        <Card><p className="font-display text-3xl font-semibold text-slate-900">{p.reliabilityPercent}%</p><p className="text-xs text-slate-500">reliable</p></Card>
      </div>

      <section>
        <h2 className="mb-3 font-display text-lg font-semibold text-slate-900">Upcoming trips</h2>
        {!p.upcomingTrips.length ? <Empty>No upcoming trips right now.</Empty> : (
          <div className="space-y-3">
            {p.upcomingTrips.map((t) => (
              <Link key={t.id} to={`/find?from=${t.origin.id}&to=${t.destination.id}`}>
                <Card className="hover:border-indigo-300">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <p className="font-semibold text-slate-900">{t.origin.name} → {t.destination.name}</p>
                    <p className="text-sm text-slate-600">{rupees(t.pricePerKgPaise)}/kg · {kg(t.capacityGrams - t.reservedGrams)} free</p>
                  </div>
                  <p className="text-sm text-slate-500">{dateTime(t.departsAt)} · {t.travelMode.toLowerCase()}</p>
                </Card>
              </Link>
            ))}
          </div>
        )}
      </section>

      <section>
        <h2 className="mb-3 font-display text-lg font-semibold text-slate-900">What people said</h2>
        {!p.reviews.length ? <Empty>No reviews yet.</Empty> : (
          <div className="space-y-3">
            {p.reviews.map((r, i) => (
              <Card key={i} className="!p-4">
                <div className="flex items-center justify-between">
                  <span className="text-sm text-amber-500">{'★'.repeat(r.score)}<span className="text-slate-300">{'★'.repeat(5 - r.score)}</span></span>
                  <span className="text-xs text-slate-400">{r.by} · {dateOnly(r.at)}</span>
                </div>
                {r.comment && <p className="mt-2 text-sm text-slate-700">“{r.comment}”</p>}
              </Card>
            ))}
          </div>
        )}
      </section>
    </div>
  )
}
