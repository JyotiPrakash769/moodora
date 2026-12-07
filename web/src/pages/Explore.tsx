import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { api, type Facet } from '../api'
import { GridSkeleton } from '../components/Skeleton'
import { Status } from '../components/Status'
import { TitleGrid } from '../components/TitleCard'
import { typeLabel } from '../format'

const PAGE = 36
const DECADES = [2020, 2010, 2000, 1990, 1980, 1970, 1960, 1950]

function Select({ label, value, onChange, children }: {
  label: string; value: string; onChange: (v: string) => void; children: React.ReactNode
}) {
  return (
    <select aria-label={label} value={value} onChange={(e) => onChange(e.target.value)}
      className="rounded-full border border-white/10 bg-graphite px-4 py-2 text-sm text-ivory">
      {children}
    </select>
  )
}

const options = (facets: Facet[] | undefined, label: (f: Facet) => string = (f) => f.name) =>
  facets?.map((f) => <option key={f.code} value={f.code}>{label(f)} ({f.count})</option>)

export function Explore() {
  const [params, setParams] = useSearchParams()
  const [draft, setDraft] = useState(params.get('q') ?? '')
  const q = params.get('q') ?? ''
  const decade = params.get('decade') ?? ''
  const filter = {
    type: params.get('type') ?? '', country: params.get('country') ?? '',
    language: params.get('language') ?? '', genre: params.get('genre') ?? '',
    sort: (params.get('sort') ?? 'popular') as 'popular' | 'newest' | 'oldest',
    yearFrom: decade ? Number(decade) : undefined, yearTo: decade ? Number(decade) + 9 : undefined,
  }

  const facets = useQuery({ queryKey: ['facets'], queryFn: api.facets, staleTime: 5 * 60_000 })
  const search = useQuery({ queryKey: ['search', q], queryFn: () => api.search(q), enabled: !!q })
  const browse = useInfiniteQuery({
    queryKey: ['browse', filter],
    queryFn: ({ pageParam }) => api.titles({ ...filter, page: pageParam, size: PAGE }),
    initialPageParam: 0,
    getNextPageParam: (last) => ((last.page + 1) * last.size < last.total ? last.page + 1 : undefined),
    enabled: !q,
  })

  const set = (key: string, value: string) => {
    const next = new URLSearchParams(params)
    if (value) next.set(key, value)
    else next.delete(key)
    setParams(next, { replace: true })
  }

  const items = q ? search.data ?? [] : browse.data?.pages.flatMap((p) => p.items) ?? []
  const total = browse.data?.pages[0]?.total
  const f = facets.data

  return (
    <div className="space-y-8">
      <div className="flex items-baseline justify-between gap-4">
        <h1 className="font-serif text-4xl">Explore</h1>
        {!q && total !== undefined && <p className="text-sm text-silver">{total.toLocaleString()} titles</p>}
      </div>
      <form onSubmit={(e) => { e.preventDefault(); set('q', draft.trim()) }}>
        <input value={draft} onChange={(e) => setDraft(e.target.value)} type="search"
          placeholder="Search titles or people in any language — Kimi no Na wa, 기생충, Shah Rukh Khan"
          aria-label="Search titles and people"
          className="w-full rounded-2xl border border-white/10 bg-graphite px-5 py-4 text-ivory placeholder:text-silver/90
                     transition focus:border-lavender/50 focus:outline-none" />
      </form>
      {!q && (
        <div className="flex flex-wrap gap-3">
          <Select label="Format" value={filter.type} onChange={(v) => set('type', v)}>
            <option value="">All formats</option>
            <option value="anime">Anime (all)</option>
            {options(f?.types, (t) => typeLabel(t.code))}
          </Select>
          <Select label="Country" value={filter.country} onChange={(v) => set('country', v)}>
            <option value="">All countries</option>{options(f?.countries)}
          </Select>
          <Select label="Language" value={filter.language} onChange={(v) => set('language', v)}>
            <option value="">All languages</option>{options(f?.languages)}
          </Select>
          <Select label="Genre" value={filter.genre} onChange={(v) => set('genre', v)}>
            <option value="">All genres</option>{options(f?.genres)}
          </Select>
          <Select label="Decade" value={decade} onChange={(v) => set('decade', v)}>
            <option value="">Any year</option>
            {DECADES.map((d) => <option key={d} value={d}>{d}s</option>)}
          </Select>
          <Select label="Sort" value={filter.sort} onChange={(v) => set('sort', v === 'popular' ? '' : v)}>
            <option value="popular">Most popular</option>
            <option value="newest">Newest</option>
            <option value="oldest">Oldest</option>
          </Select>
        </div>
      )}
      {q && (
        <button onClick={() => { setDraft(''); set('q', '') }} className="text-sm text-lavender">
          ← Clear search “{q}”
        </button>
      )}
      <Status query={q ? search : browse} empty="Nothing matches yet — try another spelling or filter." loading={<GridSkeleton />} />
      {items.length > 0 && <TitleGrid items={items} />}
      {!q && browse.hasNextPage && (
        <div className="flex justify-center">
          <button onClick={() => browse.fetchNextPage()} disabled={browse.isFetchingNextPage}
            className="rounded-full border border-white/15 px-6 py-3 text-sm font-semibold text-ivory transition
                       hover:bg-white/5 disabled:opacity-50">
            {browse.isFetchingNextPage ? 'Loading…' : 'Load more'}
          </button>
        </div>
      )}
    </div>
  )
}
