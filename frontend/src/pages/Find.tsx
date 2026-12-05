import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router-dom'
import { toast } from '../components/Toast'
import { Button, Card, ErrorBox, Field, Loading } from '../components/ui'
import { api, authLink, dateTime, kg, rupees, shareLink } from '../lib'
import type { City, RouteAlert, TripView } from '../lib'
import { useAuth } from '../auth'

const travelModes = ['BUS', 'TRAIN', 'CAR']
const sortOptions = [
  { value: 'departure', label: 'Earliest departure', compare: (a: TripView, b: TripView) => Date.parse(a.departsAt) - Date.parse(b.departsAt) },
  { value: 'price', label: 'Lowest rate', compare: (a: TripView, b: TripView) => a.pricePerKgPaise - b.pricePerKgPaise },
  { value: 'space', label: 'Most space', compare: (a: TripView, b: TripView) => availableGrams(b) - availableGrams(a) },
]

const primaryLink = 'inline-flex items-center justify-center glass-action btn-shine rounded-xl px-4 py-2.5 text-sm transition'
const textLink = 'font-semibold text-indigo-700 hover:underline'

function availableGrams(trip: TripView) {
  return Math.max(0, trip.capacityGrams - trip.reservedGrams)
}

export default function Find() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()
  const from = params.get('from') ?? ''
  const to = params.get('to') ?? ''
  const date = params.get('date') ?? ''
  const mode = params.get('mode') ?? ''
  const weight = params.get('weight') ?? ''
  const sort = sortOptions.find((option) => option.value === params.get('sort')) ?? sortOptions[0]
  const routeSelected = Boolean(from && to && from !== to)
  const hasFilters = Boolean(from || to || date || mode || weight || sort.value !== 'departure')
  const weightKg = Number(weight)
  const invalidWeight = weight !== '' && (!Number.isFinite(weightKg) || weightKg < 0.05 || weightKg > 30)

  const setFilters = (filters: Record<string, string>) => {
    const next = new URLSearchParams(params)
    for (const [key, value] of Object.entries(filters)) {
      if (value) next.set(key, value)
      else next.delete(key)
    }
    setParams(next, { replace: true })
  }

  const cities = useQuery({ queryKey: ['cities'], queryFn: () => api<City[]>('/cities'), staleTime: Infinity })
  const qs = new URLSearchParams()
  if (from) qs.set('from', from)
  if (to) qs.set('to', to)
  if (date) qs.set('date', date)
  const trips = useQuery({ queryKey: ['find', from, to, date], queryFn: () => api<TripView[]>(`/trips?${qs}`) })
  const results = (trips.data ?? [])
    .filter(trip => (!mode || trip.travelMode === mode)
      && (invalidWeight || availableGrams(trip) >= Math.round(weightKg * 1000)))
    .sort(sort.compare)

  const alert = useMutation({
    mutationFn: (route: { originCityId: number; destinationCityId: number }) => api<RouteAlert>('/alerts', { body: route }),
    onSuccess: (saved) => {
      void queryClient.invalidateQueries({ queryKey: ['alerts'] })
      toast(`Route alert saved for ${saved.origin.name} to ${saved.destination.name}.`)
    },
    onError: (error) => toast(error.message, 'err'),
  })
  const alertSaved = alert.isSuccess && alert.data.origin.id === Number(from) && alert.data.destination.id === Number(to)
  const returnTo = `/find${params.size ? `?${params}` : ''}`
  const parcelRoute = new URLSearchParams(qs)
  parcelRoute.delete('date')
  if (weight && !invalidWeight) parcelRoute.set('weight', weight)
  const parcelPath = parcelRoute.size ? `/parcels/new?${parcelRoute}` : '/parcels/new'
  const routeAlert = routeSelected && (
    user
      ? <Button type="button" variant="secondary" disabled={alert.isPending || alertSaved} onClick={() => alert.mutate({ originCityId: Number(from), destinationCityId: Number(to) })}>
          {alertSaved ? 'Alert saved' : alert.isPending ? 'Saving…' : 'Create route alert'}
        </Button>
      : <Link className={textLink} to={authLink('login', returnTo)}>Sign in to set a route alert</Link>
  )

  async function shareSearch() {
    const result = await shareLink('ParcelShare trip search', 'Browse this trip search on ParcelShare', returnTo)
    if (result === 'copied') toast('Search link copied')
    if (result === 'failed' && !navigator.share) toast('Copy the search link from your address bar.', 'err')
  }

  return (
    <div className="mx-auto max-w-6xl pb-8">
      <header className="relative isolate overflow-hidden rounded-3xl bg-linear-to-br from-[#321367] via-[#5926a8] to-[#087068] px-6 pb-14 pt-9 text-white sm:px-10 sm:pb-17 sm:pt-12">
        <h1 className="max-w-2xl font-display text-4xl font-semibold leading-tight tracking-tight sm:text-5xl">Find a trip for your parcel</h1>
        <p className="mt-3 max-w-lg text-sm leading-relaxed text-white/90 sm:text-base">Compare travellers by route, departure, rate and room for your parcel.</p>
      </header>

      <section aria-label="Trip filters" className="relative mx-3 -mt-6 rounded-2xl border border-indigo-100 bg-white p-4 shadow-sm sm:mx-6 sm:p-6">
        <div className="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] items-end gap-3 md:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)_minmax(0,1fr)]">
          <Field label="From">
            <select value={from} disabled={cities.isPending || cities.isError} onChange={(event) => setFilters({ from: event.target.value })}>
              <option value="">Any city</option>
              {cities.data?.map(city => <option key={city.id} value={city.id} disabled={String(city.id) === to}>{city.name}</option>)}
            </select>
          </Field>
          <Button type="button" variant="secondary" aria-label="Swap origin and destination" className="h-11 w-11 px-0" disabled={!from && !to} onClick={() => setFilters({ from: to, to: from })}>
            <span aria-hidden>⇄</span>
          </Button>
          <Field label="To">
            <select value={to} disabled={cities.isPending || cities.isError} onChange={(event) => setFilters({ to: event.target.value })}>
              <option value="">Any city</option>
              {cities.data?.map(city => <option key={city.id} value={city.id} disabled={String(city.id) === from}>{city.name}</option>)}
            </select>
          </Field>
          <div className="col-span-full md:col-span-1">
            <Field label="Departure date"><input type="date" value={date} onChange={(event) => setFilters({ date: event.target.value })} /></Field>
          </div>
        </div>
        {cities.error && <div className="mt-3 flex flex-wrap items-center gap-2"><ErrorBox error={cities.error} /><Button type="button" variant="secondary" onClick={() => void cities.refetch()}>Retry city list</Button></div>}
        <div className="mt-4 grid gap-3 border-t border-slate-100 pt-4 sm:grid-cols-2 lg:grid-cols-4">
          <Field label="Travel mode">
            <select value={mode} onChange={(event) => setFilters({ mode: event.target.value })}>
              <option value="">Any mode</option>
              {travelModes.map(option => <option key={option} value={option}>{option[0] + option.slice(1).toLowerCase()}</option>)}
            </select>
          </Field>
          <Field label="Parcel weight (kg)">
            <input type="number" inputMode="decimal" min={0.05} max={30} step="any" placeholder="Any weight" value={weight}
              aria-invalid={invalidWeight} aria-describedby={invalidWeight ? 'weight-error' : undefined}
              onChange={(event) => setFilters({ weight: event.target.value })} />
          </Field>
          <Field label="Sort by">
            <select value={sort.value} onChange={(event) => setFilters({ sort: event.target.value === 'departure' ? '' : event.target.value })}>
              {sortOptions.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
            </select>
          </Field>
          <div className="flex flex-wrap items-end gap-2">
            <Button type="button" variant="secondary" disabled={!hasFilters} onClick={() => setParams({}, { replace: true })}>Reset</Button>
            <Button type="button" variant="ghost" onClick={() => void shareSearch()}>Share search</Button>
          </div>
        </div>
        {invalidWeight && <p id="weight-error" className="mt-2 text-sm text-red-700" role="alert">Enter a parcel weight between 0.05 kg and 30 kg to filter for available space.</p>}
      </section>

      <section aria-labelledby="trip-results" className="mt-8">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 id="trip-results" className="font-display text-2xl font-semibold text-slate-900">Available trips</h2>
            {trips.isSuccess && <p className="mt-1 text-sm text-slate-600" role="status">{results.length} {results.length === 1 ? 'trip' : 'trips'} found</p>}
          </div>
          {results.length > 0 && routeAlert}
        </div>
        {trips.isPending ? <Loading /> : trips.error ? (
          <Card>
            <ErrorBox error={trips.error} />
            <Button type="button" variant="secondary" className="mt-3" onClick={() => void trips.refetch()}>Retry search</Button>
          </Card>
        ) : results.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-indigo-200 bg-indigo-50/60 px-6 py-10 text-center">
            <h3 className="font-display text-xl font-semibold text-slate-900">{hasFilters ? 'No trips match these filters' : 'No upcoming trips yet'}</h3>
            <p className="mx-auto mt-2 max-w-md text-sm text-slate-600">
              {routeSelected ? 'Set an alert for this route or post your parcel so travellers can make an offer.'
                : hasFilters ? 'Try a different route or clear the date, travel mode and weight filters.'
                  : 'Post a trip to share your spare space, or post a parcel so travellers can make an offer.'}
            </p>
            <div className="mt-5 flex flex-wrap items-center justify-center gap-4">
              {routeAlert}
              <Link className={primaryLink} to={hasFilters ? parcelPath : '/trips/new'}>{hasFilters ? 'Post a parcel' : 'Post a trip'}</Link>
              {!hasFilters && <Link className={textLink} to="/parcels/new">Post a parcel</Link>}
            </div>
          </div>
        ) : (
          <ul className="grid list-none gap-4 lg:grid-cols-2">
            {results.map(trip => <li key={trip.id}><FindCard trip={trip} signedIn={Boolean(user)} parcelGrams={weight && !invalidWeight ? Math.round(weightKg * 1000) : undefined} /></li>)}
          </ul>
        )}
      </section>
    </div>
  )
}

function FindCard({ trip, signedIn, parcelGrams }: { trip: TripView; signedIn: boolean; parcelGrams?: number }) {
  const free = availableGrams(trip)
  const path = `/trips/${trip.id}`
  const route = `${trip.origin.name} to ${trip.destination.name}`
  return (
    <Card className="h-full">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="font-display text-xl font-semibold text-slate-900">{trip.origin.name} <span aria-label="to">→</span> {trip.destination.name}</h3>
          <p className="mt-1 text-sm text-slate-600"><time dateTime={trip.departsAt}>{dateTime(trip.departsAt)}</time> · {trip.travelMode.toLowerCase()}</p>
        </div>
        <div className="rounded-xl bg-indigo-50 px-3 py-2 text-indigo-950">
          <p className="font-display text-xl font-semibold">{rupees(trip.pricePerKgPaise)}<span className="text-xs font-normal"> / kg</span></p>
        </div>
      </div>
      <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
        <Link to={`/u/${trip.traveller.id}`} className={textLink}>{trip.traveller.name}</Link>
        {trip.traveller.verifiedTraveller && <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-800">Verified traveller</span>}
      </div>
      <p className="mt-1 text-xs text-slate-600">
        {trip.traveller.ratingCount ? `★ ${trip.traveller.ratingAvg.toFixed(1)} (${trip.traveller.ratingCount})` : 'No ratings yet'} · {trip.traveller.completedDeliveries} deliveries
      </p>
      <div className="mt-3 rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-700">
        <p className="font-medium">{kg(free)} available</p>
        {parcelGrams !== undefined && (
          <p className="mt-1">Estimated transport for {kg(parcelGrams)} · <strong>{rupees(Math.max(5000, Math.ceil(trip.pricePerKgPaise * parcelGrams / 1000)))}</strong></p>
        )}
      </div>
      <div className="mt-4 flex flex-wrap items-center gap-2 border-t border-slate-200/70 pt-4">
        <Link to={signedIn ? path : authLink('login', path)} className={primaryLink}>{signedIn ? 'View trip' : 'Sign in to book'}</Link>
        <Button type="button" variant="secondary" aria-label={`Share trip from ${route}`} onClick={async () => {
          const result = await shareLink('A trip on ParcelShare', `${route} on ${dateTime(trip.departsAt)}`, path)
          if (result === 'copied') toast('Trip link copied')
          if (result === 'failed' && !navigator.share) toast('Could not copy the trip link.', 'err')
        }}>Share trip</Button>
      </div>
    </Card>
  )
}
