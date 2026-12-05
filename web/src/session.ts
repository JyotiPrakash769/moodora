import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useSyncExternalStore } from 'react'
import { api, tokenStore } from './api'

/** Query keys that hold personal data; dropped from the cache whenever the signed-in account changes. */
export const PERSONAL_KEYS = ['me', 'prefs', 'watchlist', 'state', 'forYou', 'watched', 'sessions', 'moodHistory']

function subscribe(onChange: () => void) {
  window.addEventListener('moodora:auth', onChange)
  window.addEventListener('storage', onChange) // sign in/out in another tab
  return () => {
    window.removeEventListener('moodora:auth', onChange)
    window.removeEventListener('storage', onChange)
  }
}

export function useToken() {
  return useSyncExternalStore(subscribe, tokenStore.get)
}

export function useSession() {
  const token = useToken()
  const me = useQuery({ queryKey: ['me', token], queryFn: api.me, enabled: !!token, staleTime: 5 * 60_000 })
  return { signedIn: !!token, user: me.data, loading: !!token && me.isPending }
}

export function usePreferences(enabled = true) {
  const token = useToken()
  return useQuery({ queryKey: ['prefs', token], queryFn: api.preferences, enabled: !!token && enabled })
}

/** Mount once: clears personal caches when the token changes, so one account never sees another's data. */
export function useAuthCacheReset() {
  const token = useToken()
  const qc = useQueryClient()
  useEffect(() => {
    qc.removeQueries({ predicate: (q) => PERSONAL_KEYS.includes(String(q.queryKey[0])) && q.queryKey[1] !== token })
  }, [token, qc])
}
