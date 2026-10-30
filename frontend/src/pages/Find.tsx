import { useMutation, useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { toast } from '../components/Toast'
import { Button, Card, Empty, ErrorBox, Field, ListSkeleton } from '../components/ui'
import { api, dateTime, kg, rupees, shareLink } from '../lib'
import type { City, RouteAlert, TripView } from '../lib'
import { useAuth } from '../auth'

/**
 * The public front door of the marketplace: anyone can look for a traveller without an account, then sign up to book.
 * The filters live in the address, so a search can be shared or bookmarked.
 */
export default function Find() {
  const { user } = useAuth()
  const nav = useNavigate()
  const [params, setParams] = useSearchParams()
  const from = params.get('from') ?? ''
  const to = params.get('to') ?? ''
  const date = params.get('date') ?? ''
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params)
    if (v) next.set(k, v)
    else next.delete(k)
    setParams(next, { replace: true })
  }

  const cities = useQuery({ queryKey: ['cities'], queryFn: () => api<City[]>('/cities'), staleTime: Infinity })
  const qs = new URLSearchParams()
  if (from) qs.set('from', from)
  if (to) qs.set('to', to)
  if (date) qs.set('date', date)
  const trips = useQuery({ queryKey: ['find', from, to, date], queryFn: () => api<TripView[]>(`/trips?${qs}`) })

  const alert = useMutation({
    mutationFn: () => api<RouteAlert>('/alerts', { body: { originCityId: Number(from), destinationCityId: Number(to) } }),
    onSuccess: (a) => toast(`We will tell you when someone travels ${a.origin.name} to ${a.destination.name}.`),
    onError: (e) => toast(e instanceof Error ? e.message : 'Could not save the alert', 'err'),
  })
  const canAlert = Boolean(from && to && from !== to)
  const wantAlert = () => (user ? alert.mutate() : nav('/login'))

  return (
    <div className="mx-auto max-w-4xl">
      <div className="mb-8 text-center">
        <h1 className="font-display text-4xl font-semibold tracking-tight text-slate-900 sm:text-5xl">Find someone already going your way</h1>
        <p className="mx-auto mt-3 max-w-xl text-slate-600">Browse real trips between cities. See who is travelling, how much room they have and what it costs. Create an account when you are ready to book.</p>
      </div>

      <Card className="mb-5 grid gap-3 sm:grid-cols-3">
        <Field label="From">
          <select value={from} onChange={(e) => set('from', e.target.value)}>
            <option value="">Anywhere</option>
            {cities.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </Field>
        <Field label="To">
          <select value={to} onChange={(e) => set('to', e.target.value)}>
            <option value="">Anywhere</option>
            {cities.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </Field>
        <Field label="Date"><input type="date" value={date} onChange={(e) => set('date', e.target.value)} /></Field>
      </Card>

      {trips.isLoading ? <ListSkeleton /> : trips.error ? <ErrorBox error={trips.error} /> : !trips.data?.length ? (
        <Empty>
          <p>No trips match this search yet.</p>
          {canAlert && (
            <div className="mt-4">
              <Button onClick={wantAlert} disabled={alert.isPending}>Alert me when someone travels this route</Button>
            </div>
          )}
        </Empty>
      ) : (
        <>
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <p className="text-sm text-slate-600">{trips.data.length} {trips.data.length === 1 ? 'trip' : 'trips'} found</p>
            {canAlert && <Button variant="secondary" onClick={wantAlert} disabled={alert.isPending}>Alert me about this route</Button>}
          </div>
          <div className="stagger space-y-3">
            {trips.data.map((t) => <FindCard key={t.id} trip={t} signedIn={Boolean(user)} />)}
          </div>
        </>
      )}
    </div>
  )
}

function FindCard({ trip, signedIn }: { trip: TripView; signedIn: boolean }) {
  const free = trip.capacityGrams - trip.reservedGrams
  const share = async () => {
    const r = await shareLink('A trip on ParcelShare', `${trip.origin.name} to ${trip.destination.name} on ${dateTime(trip.departsAt)}`,
      `/find?from=${trip.origin.id}&to=${trip.destination.id}`)
    if (r === 'copied') toast('Link copied')
  }
  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="font-display text-xl font-semibold text-slate-900">{trip.origin.name} → {trip.destination.name}</p>
          <p className="mt-1 text-sm text-slate-600">{dateTime(trip.departsAt)} · {trip.travelMode.toLowerCase()}</p>
          <p className="mt-2 text-sm">
            <Link to={`/u/${trip.traveller.id}`} className="font-medium text-indigo-600 hover:underline">{trip.traveller.name}</Link>
            <span className="ml-2 text-xs text-slate-500">
              {trip.traveller.ratingCount ? `★ ${trip.traveller.ratingAvg.toFixed(1)} (${trip.traveller.ratingCount})` : 'New traveller'} · {trip.traveller.completedDeliveries} deliveries
              {trip.traveller.verifiedTraveller && <span className="ml-1 text-emerald-600">✓ verified</span>}
            </span>
          </p>
        </div>
        <div className="text-right">
          <p className="font-display text-2xl font-semibold text-slate-900">{rupees(trip.pricePerKgPaise)}<span className="text-sm font-normal text-slate-500"> / kg</span></p>
          <p className="text-xs text-slate-500">{kg(free)} free</p>
        </div>
      </div>
      <div className="mt-4 flex flex-wrap gap-2">
        {signedIn
          ? <Link to={`/trips/${trip.id}`} className="btn-shine inline-block rounded-xl bg-gradient-to-r from-indigo-500 via-violet-500 to-cyan-400 px-4 py-2 text-sm font-semibold text-white">Send a parcel with {trip.traveller.name.split(' ')[0]}</Link>
          : <Link to="/register" className="btn-shine inline-block rounded-xl bg-gradient-to-r from-indigo-500 via-violet-500 to-cyan-400 px-4 py-2 text-sm font-semibold text-white">Sign up to send a parcel</Link>}
        <Button variant="secondary" onClick={share}>Share</Button>
      </div>
    </Card>
  )
}
