import { MotionConfig, motion } from 'motion/react'
import { NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { useEffect, useRef, useState } from 'react'
import { useAuthCacheReset, usePreferences, useSession } from '../session'

const NAV = [
  { to: '/', label: 'Home' },
  { to: '/discover', label: 'Discover' },
  { to: '/mood', label: 'Mood AI', special: true },
  { to: '/watchlist', label: 'Watchlist' },
  { to: '/profile', label: 'Profile' },
]

/** Floating pill nav: hides on scroll down, returns on scroll up (spec §7.3). */
function useHideOnScroll() {
  const [hidden, setHidden] = useState(false)
  const last = useRef(0)
  useEffect(() => {
    const onScroll = () => {
      const y = window.scrollY
      setHidden(y > last.current && y > 120)
      last.current = y
    }
    window.addEventListener('scroll', onScroll, { passive: true })
    return () => window.removeEventListener('scroll', onScroll)
  }, [])
  return hidden
}

export function Layout() {
  const hidden = useHideOnScroll()
  const { pathname } = useLocation()
  useAuthCacheReset()
  const { signedIn, user } = useSession()
  const prefs = usePreferences()
  const reduce = !!prefs.data?.reducedMotion
  // CSS transitions and spinners follow the account setting too, not only Motion's animations.
  useEffect(() => {
    document.documentElement.classList.toggle('reduce-motion', reduce)
  }, [reduce])

  return (
    // The account's reduced-motion setting follows the person across devices; otherwise the OS setting applies.
    <MotionConfig reducedMotion={reduce ? 'always' : 'user'}>
    <div className="min-h-dvh">
      {/* Back and forward return to where you were; new pages start at the top. */}
      <ScrollRestoration />
      <a href="#content" className="sr-only z-[60] rounded-full bg-ivory px-4 py-2 font-semibold text-obsidian focus:not-sr-only
                                    focus:fixed focus:left-4 focus:top-4">Skip to content</a>
      <header className="mx-auto flex max-w-7xl items-center justify-between px-4 pt-6 sm:px-6">
        <NavLink to="/" className="text-sm font-extrabold tracking-[0.35em]">MOODORA</NavLink>
        {signedIn
          ? <NavLink to="/profile" className="text-sm text-silver hover:text-ivory">{user ? user.displayName ?? user.username : ''}</NavLink>
          : pathname !== '/signin' && <NavLink to={`/signin?next=${pathname}`} className="rounded-full border border-white/15 px-4 py-1.5 text-sm font-semibold hover:bg-white/5">Sign in</NavLink>}
      </header>

      <motion.main id="content" tabIndex={-1} key={pathname} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
        className="mx-auto max-w-7xl px-4 pt-8 pb-36 outline-none sm:px-6">
        <Outlet />
      </motion.main>

      <motion.nav
        aria-label="Primary"
        animate={{ y: hidden ? 120 : 0 }}
        transition={{ type: 'spring', stiffness: 380, damping: 34 }}
        className="fixed inset-x-0 bottom-5 z-50 mx-auto flex w-fit max-w-[calc(100vw-1rem)] items-center gap-0.5 rounded-full sm:gap-1 border border-white/10
                   bg-graphite/70 p-1.5 shadow-2xl shadow-black/60 backdrop-blur-xl"
      >
        {NAV.map((n) => (
          <NavLink key={n.to} to={n.to} end={n.to === '/'}
            className={({ isActive }) =>
              `relative whitespace-nowrap rounded-full px-2.5 py-2.5 text-[13px] font-medium transition-colors sm:px-5 sm:text-sm
               ${n.special ? 'mx-0.5 font-semibold sm:mx-1' : ''} ${isActive ? 'text-ivory' : 'text-silver hover:text-ivory'}`}>
            {({ isActive }) => (
              <>
                {isActive && (
                  <motion.span layoutId="nav-pill" className="absolute inset-0 rounded-full bg-white/10"
                    transition={{ type: 'spring', stiffness: 420, damping: 32 }} />
                )}
                {n.special && !isActive && (
                  <span className="absolute inset-0 rounded-full bg-gradient-to-r from-violet/40 to-lavender/30" />
                )}
                <span className="relative">{n.label}</span>
              </>
            )}
          </NavLink>
        ))}
      </motion.nav>
    </div>
    </MotionConfig>
  )
}
