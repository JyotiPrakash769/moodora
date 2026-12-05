import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { api } from '../api'
import { Status } from '../components/Status'
import { TitleGrid } from '../components/TitleCard'

const TYPES = [['', 'All formats'], ['movie', 'Films'], ['drama', 'Dramas'], ['series', 'Series'],
  ['anime_film', 'Anime films'], ['animated_film', 'Animated films']] as const
const COUNTRIES = [['', 'All countries'], ['IN', 'India'], ['KR', 'South Korea'], ['JP', 'Japan'], ['TH', 'Thailand'],
  ['FR', 'France'], ['US', 'United States'], ['BR', 'Brazil']] as const

export function Explore() {
  const [params, setParams] = useSearchParams()
  const [draft, setDraft] = useState(params.get('q') ?? '')
  const q = params.get('q') ?? ''
  const filter = { type: params.get('type') ?? '', country: params.get('country') ?? '', genre: params.get('genre') ?? '' }

  const genres = useQuery({ queryKey: ['genres'], queryFn: api.genres, staleTime: Infinity })
  const results = useQuery({
    queryKey: ['explore', q, filter],
    queryFn: async () => (q ? { items: await api.search(q) } : api.titles(filter)),
  })

  const set = (key: string, value: string) => {
    const next = new URLSearchParams(params)
    if (value) next.set(key, value)
    else next.delete(key)
    setParams(next, { replace: true })
  }

  const select = 'rounded-full border border-white/10 bg-graphite px-4 py-2 text-sm text-ivory'
  return (
    <div className="space-y-8">
      <h1 className="font-serif text-4xl">Explore</h1>
      <form onSubmit={(e) => { e.preventDefault(); set('q', draft.trim()) }}>
        <input value={draft} onChange={(e) => setDraft(e.target.value)} type="search"
          placeholder="Search titles in any language — e.g. Kimi no Na wa, 기생충, Dangal"
          aria-label="Search titles"
          className="w-full rounded-2xl border border-white/10 bg-graphite px-5 py-4 text-ivory placeholder:text-silver/70
                     transition focus:border-lavender/50 focus:outline-none" />
      </form>
      {!q && (
        <div className="flex flex-wrap gap-3">
          <select aria-label="Format" className={select} value={filter.type} onChange={(e) => set('type', e.target.value)}>
            {TYPES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
          <select aria-label="Country" className={select} value={filter.country} onChange={(e) => set('country', e.target.value)}>
            {COUNTRIES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
          <select aria-label="Genre" className={select} value={filter.genre} onChange={(e) => set('genre', e.target.value)}>
            <option value="">All genres</option>
            {genres.data?.map((g) => <option key={g.slug} value={g.slug}>{g.name}</option>)}
          </select>
        </div>
      )}
      {q && (
        <button onClick={() => { setDraft(''); set('q', '') }} className="text-sm text-lavender">
          ← Clear search “{q}”
        </button>
      )}
      <Status query={results} empty="Nothing matches yet — try another spelling or filter." />
      {results.data && <TitleGrid items={results.data.items} />}
    </div>
  )
}
