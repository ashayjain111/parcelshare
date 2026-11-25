import { useQuery } from '@tanstack/react-query'
import { MotionConfig, motion as m } from 'motion/react'
import { Suspense, useEffect, useState } from 'react'
import { Link, NavLink, Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../auth'
import { authLink, fetchConfig } from '../lib'
import { useMotion } from '../motion'
import Logo from './Logo'
import NotificationBell from './NotificationBell'
import ScrollProgress from './ScrollProgress'
import StreetBackground from './StreetBackground'
import { Toaster } from './Toast'
import { Loading } from './ui'

const link = ({ isActive }: { isActive: boolean }) =>
  `rounded-lg px-3 py-1.5 text-sm font-medium transition ${isActive ? 'bg-slate-900/10 text-slate-900' : 'text-slate-500 hover:text-slate-900'}`

export default function Layout() {
  const { user, logout } = useAuth()
  const loc = useLocation()
  // the mobile menu is open only for the page it was opened on, so navigating closes it without an effect
  const [menuPath, setMenuPath] = useState<string | null>(null)
  const menu = menuPath === loc.pathname
  const [motion, setMotion] = useMotion()
  const config = useQuery({ queryKey: ['config'], queryFn: fetchConfig, staleTime: Infinity })
  const landing = loc.pathname === '/' && !user

  // The pointer spotlight uses CSS variables, updated at most once per frame.
  useEffect(() => {
    let raf = 0
    const move = (e: PointerEvent) => {
      if (raf) return
      raf = requestAnimationFrame(() => {
        document.documentElement.style.setProperty('--mx', `${e.clientX}px`)
        document.documentElement.style.setProperty('--my', `${e.clientY}px`)
        raf = 0
      })
    }
    window.addEventListener('pointermove', move, { passive: true })
    return () => window.removeEventListener('pointermove', move)
  }, [])

  const items: [string, string, boolean?][] = [
    ['/trips', 'Trips'],
    ['/parcels/new', 'Send parcel'],
    ['/trips/new', 'Post trip'],
    ['/parcels', 'My parcels', true],
    ['/my-trips', 'My trips'],
    ['/bookings', 'Bookings'],
  ]

  return (
    <MotionConfig reducedMotion={motion === 'calm' ? 'always' : 'never'}>
    {motion === 'full' && <StreetBackground />}
    <div className="relative z-[1] min-h-screen">
      {!landing && (
        <a href="#main" className="sr-only z-[80] rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white focus:not-sr-only focus:fixed focus:left-4 focus:top-4">
          Skip to content
        </a>
      )}
      <ScrollProgress />
      <Toaster />
      {config.data?.demoMode && (
        <div className="relative z-50 bg-amber-100 px-4 py-1.5 text-center text-xs font-medium text-amber-800">
          Demo mode: payments are simulated and booking steps can be fast-forwarded.
        </div>
      )}
      <header className="sticky top-3 z-40 px-3">
        <div className="glass mx-auto flex max-w-6xl items-center justify-between rounded-2xl px-4 py-2.5">
          <Link to={user ? '/trips' : '/'} className="flex items-center gap-2.5 font-display text-lg font-semibold tracking-tight text-slate-900">
            <Logo />
            ParcelShare
          </Link>

          <nav className="hidden items-center gap-1 lg:flex" aria-label="Main">
            {user ? (
              <>
                {items.map(([to, label, end]) => <NavLink key={to} to={to} end={end} className={link}>{label}</NavLink>)}
                {user.role === 'ADMIN' && <NavLink to="/admin" className={link}>Admin</NavLink>}
              </>
            ) : (
              <>
                <NavLink to="/find" className={link}>Find a trip</NavLink>
                <NavLink to="/prohibited" className={link}>What you can send</NavLink>
                <NavLink to="/terms" className={link}>Terms</NavLink>
              </>
            )}
          </nav>

          <div className="flex items-center gap-2">
            {user ? (
              <>
                <NotificationBell />
                <NavLink to="/profile" className="hidden items-center gap-2 rounded-xl border border-slate-900/10 bg-slate-900/[0.04] py-1 pl-1 pr-3 text-sm font-medium text-slate-800 transition hover:bg-slate-900/10 sm:flex">
                  <span className="grid h-7 w-7 place-items-center rounded-lg bg-gradient-to-br from-indigo-500 to-cyan-400 text-xs font-bold text-white">
                    {user.fullName.trim()[0]?.toUpperCase()}
                  </span>
                  {user.fullName.split(' ')[0]}
                </NavLink>
                <button onClick={logout} className="hidden cursor-pointer rounded-lg px-2.5 py-1.5 text-sm text-slate-500 transition hover:text-slate-900 sm:block">
                  Log out
                </button>
              </>
            ) : (
              <>
                <Link to="/login" className="rounded-lg px-3 py-1.5 text-sm font-medium text-slate-600 transition hover:text-slate-900">Log in</Link>
                <Link to="/register" className="glass-action btn-shine rounded-xl px-4 py-2 text-sm transition">
                  Get started
                </Link>
              </>
            )}
            {user && (
              <button
                aria-label="Menu"
                aria-expanded={menu}
                onClick={() => setMenuPath(menu ? null : loc.pathname)}
                className="grid h-9 w-9 cursor-pointer place-items-center rounded-xl border border-slate-900/10 bg-slate-900/[0.04] lg:hidden"
              >
                <span className="relative block h-3 w-4">
                  <span className={`absolute left-0 top-0 h-[1.5px] w-4 bg-slate-800 transition ${menu ? 'translate-y-[5px] rotate-45' : ''}`} />
                  <span className={`absolute left-0 top-[5px] h-[1.5px] w-4 bg-slate-800 transition ${menu ? 'opacity-0' : ''}`} />
                  <span className={`absolute left-0 top-[10px] h-[1.5px] w-4 bg-slate-800 transition ${menu ? '-translate-y-[5px] -rotate-45' : ''}`} />
                </span>
              </button>
            )}
          </div>
        </div>

        {user && menu && (
          <div className="glass mx-auto mt-2 max-w-6xl rounded-2xl bg-white/95 p-2 lg:hidden">
            {items.map(([to, label, end]) => <NavLink key={to} to={to} end={end} className={({ isActive }) => `block ${link({ isActive })} py-2.5`}>{label}</NavLink>)}
            {user.role === 'ADMIN' && <NavLink to="/admin" className={({ isActive }) => `block ${link({ isActive })} py-2.5`}>Admin</NavLink>}
            <NavLink to="/profile" className={({ isActive }) => `block ${link({ isActive })} py-2.5`}>Profile</NavLink>
            <button onClick={logout} className="block w-full cursor-pointer rounded-lg px-3 py-2.5 text-left text-sm text-slate-500">Log out</button>
          </div>
        )}
      </header>

      {landing ? (
        <Suspense fallback={<Loading />}>
          <Outlet />
        </Suspense>
      ) : (
        <m.main
          id="main"
          tabIndex={-1}
          key={loc.pathname}
          initial={{ opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.45, ease: [0.2, 0.7, 0.2, 1] }}
          className="mx-auto max-w-6xl px-4 pb-16 pt-10"
        >
          <Suspense fallback={<Loading />}>
            <Outlet />
          </Suspense>
        </m.main>
      )}

      <button
        onClick={() => setMotion(motion === 'full' ? 'calm' : 'full')}
        title={motion === 'full' ? 'Switch to calm motion (less movement)' : 'Switch to full motion (3D effects and animation)'}
        aria-pressed={motion === 'full'}
        className="glass fixed bottom-4 right-4 z-50 flex cursor-pointer items-center gap-2 rounded-full px-3.5 py-2 text-xs font-medium text-slate-700 transition hover:text-slate-900"
      >
        <span className={`h-2 w-2 rounded-full ${motion === 'full' ? 'bg-cyan-400 shadow-[0_0_10px_2px_rgba(56,189,248,0.8)]' : 'bg-slate-400'}`} />
        {motion === 'full' ? 'Full motion' : 'Calm motion'}
      </button>

      <footer className="relative z-[1] mx-auto max-w-6xl border-t border-slate-900/10 px-4 py-8 text-center text-xs text-slate-500">
        <Link to="/find" className="transition hover:text-slate-900">Find a trip</Link>
        <span className="mx-2">·</span>
        <Link to="/prohibited" className="transition hover:text-slate-900">What you can send</Link>
        <span className="mx-2">·</span>
        <Link to="/terms" className="transition hover:text-slate-900">Terms of use</Link>
        <p className="mt-2">ParcelShare connects people. It does not carry, inspect or insure parcels.</p>
      </footer>
    </div>
    </MotionConfig>
  )
}

export function RequireAuth({ admin = false }: { admin?: boolean }) {
  const { user, loading } = useAuth()
  const { pathname, search, hash } = useLocation()
  if (loading) return <Loading />
  if (!user) return <Navigate to={authLink('login', pathname + search + hash)} replace />
  if (admin && user.role !== 'ADMIN') return <Navigate to="/" replace />
  return <Outlet />
}
