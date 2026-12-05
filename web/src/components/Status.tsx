import type { UseQueryResult } from '@tanstack/react-query'

/** Shared loading / error / empty states so every screen handles them the same way. */
export function Status({ query, empty }: { query: UseQueryResult<unknown>; empty?: string }) {
  if (query.isPending) {
    return <div className="h-48 animate-pulse rounded-3xl bg-graphite/60" aria-label="Loading" />
  }
  if (query.isError) {
    return (
      <div role="alert" className="rounded-3xl border border-white/10 bg-graphite/60 p-6 text-silver">
        <p className="font-semibold text-ivory">Can’t reach MOODORA right now.</p>
        <p className="mt-1 text-sm">{query.error.message}. The server may be offline — try again shortly.</p>
        <button onClick={() => query.refetch()} className="mt-4 rounded-full border border-white/15 px-4 py-2 text-sm
                                                     text-ivory hover:bg-white/5">Retry</button>
      </div>
    )
  }
  const data = query.data as { items?: unknown[]; pages?: { items: unknown[] }[] } | unknown[] | undefined
  const len = Array.isArray(data) ? data.length
    : data?.pages ? data.pages.reduce((n, p) => n + p.items.length, 0) : data?.items?.length
  if (empty && len === 0) return <p className="text-silver">{empty}</p>
  return null
}
