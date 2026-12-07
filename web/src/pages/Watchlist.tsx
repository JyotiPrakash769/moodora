import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { motion } from 'motion/react'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api, type TitleSummary } from '../api'
import { GridSkeleton } from '../components/Skeleton'
import { Status } from '../components/Status'
import { TitleCard } from '../components/TitleCard'
import { useToken } from '../session'
import { field } from './SignIn'

export function SignedOutPrompt({ heading, body, next }: { heading: string; body: string; next: string }) {
  return (
    <div className="max-w-xl space-y-5">
      <h1 className="font-serif text-4xl">{heading}</h1>
      <p className="text-silver">{body}</p>
      <div className="flex gap-3">
        <Link to={`/signin?next=${next}`} className="rounded-full bg-ivory px-6 py-3 font-semibold text-obsidian">Sign in</Link>
        <Link to={`/signin?mode=up&next=${next}`} className="rounded-full border border-white/15 px-6 py-3 font-semibold">
          Create account
        </Link>
      </div>
    </div>
  )
}

export function Watchlist() {
  const token = useToken()
  if (!token) {
    return <SignedOutPrompt heading="Watchlist" next="/watchlist"
      body="Save films and series, sort them into lists, mark what you've watched and rate it. Everything syncs between web and Android." />
  }
  return <Library token={token} />
}

function Library({ token }: { token: string }) {
  const [params, setParams] = useSearchParams()
  const tab = params.get('list') ?? ''
  const qc = useQueryClient()
  const watchlist = useQuery({
    queryKey: ['watchlist', token, tab || 'default'],
    queryFn: () => api.watchlist(tab || undefined),
    enabled: tab !== 'watched',
  })
  const lists = useQuery({ queryKey: ['watchlist', token, 'lists'], queryFn: api.lists })
  const watched = useQuery({ queryKey: ['watched', token], queryFn: () => api.watched(), enabled: tab === 'watched' })
  const refresh = () => {
    for (const k of ['watchlist', 'state', 'forYou', 'watched', 'feelsLike', 'hiddenGems']) qc.invalidateQueries({ queryKey: [k] })
  }
  const remove = useMutation({
    mutationFn: (titleId: string) => api.unsave(titleId, tab || undefined),
    onSuccess: refresh,
  })
  const [newName, setNewName] = useState<string | null>(null)
  const create = useMutation({
    mutationFn: (name: string) => api.createList(name),
    onSuccess: (l) => { setNewName(null); refresh(); setParams({ list: l.id }) },
  })
  const del = useMutation({
    mutationFn: (id: string) => api.deleteList(id),
    onSuccess: () => { setParams({}); refresh() },
  })

  const current = watchlist.data?.list
  const tabs = [...(lists.data ?? []).map((l) => ({ id: l.isDefault ? '' : l.id, name: l.name, count: l.count })),
    { id: 'watched', name: 'Watched', count: watched.data?.total }]

  return (
    <div className="space-y-8">
      <h1 className="font-serif text-4xl">Your library</h1>

      <div className="flex flex-wrap items-center gap-2">
        {tabs.map((t) => (
          <button key={t.id || 'default'} onClick={() => setParams(t.id ? { list: t.id } : {})}
            className={`relative rounded-full px-4 py-2 text-sm font-medium transition-colors
              ${tab === t.id ? 'text-ivory' : 'text-silver hover:text-ivory'}`}>
            {tab === t.id && <motion.span layoutId="lib-tab" className="absolute inset-0 rounded-full bg-white/10" />}
            <span className="relative">{t.name}{t.count !== undefined && <span className="ml-1.5 text-silver">{t.count}</span>}</span>
          </button>
        ))}
        {newName === null ? (
          <button onClick={() => setNewName('')} className="rounded-full border border-dashed border-white/15 px-4 py-2 text-sm text-silver hover:text-ivory">
            + New list
          </button>
        ) : (
          <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); if (newName.trim()) create.mutate(newName.trim()) }}>
            <input autoFocus value={newName} onChange={(e) => setNewName(e.target.value)} maxLength={60}
              placeholder="Rainy Sundays" className={`${field} !w-48 !py-2 text-sm`}
              onKeyDown={(e) => e.key === 'Escape' && setNewName(null)} />
            <button className="rounded-full bg-ivory px-4 text-sm font-semibold text-obsidian">Create</button>
          </form>
        )}
      </div>
      {create.isError && <p role="alert" className="text-sm text-rose-300">{create.error.message}</p>}

      {tab === 'watched' ? (
        <>
          <Status query={watched} empty="Nothing marked as watched yet. Use “Mark watched” on any title." loading={<GridSkeleton count={6} />} />
          {watched.data && <Grid items={watched.data.items.map((w) => ({ t: w.title, rating: w.rating, watched: true }))} />}
        </>
      ) : (
        <>
          <Status query={watchlist} empty={current?.isDefault
            ? 'Nothing saved yet. Tap “Save to watchlist” on any title.' : 'This list is empty.'} loading={<GridSkeleton count={6} />} />
          {watchlist.data && (
            <Grid items={watchlist.data.items.map((i) => ({ t: i.title, rating: i.rating, watched: i.watched, note: i.note }))}
              onRemove={(id) => remove.mutate(id)} />
          )}
          {current && !current.isDefault && (
            <button onClick={() => { if (confirm(`Delete the list “${current.name}”? Titles stay in your other lists.`)) del.mutate(current.id) }}
              className="text-sm text-silver hover:text-rose-300">Delete this list</button>
          )}
        </>
      )}
    </div>
  )
}

type Entry = { t: TitleSummary; rating: number | null; watched: boolean; note?: string | null }

function Grid({ items, onRemove }: { items: Entry[]; onRemove?: (id: string) => void }) {
  return (
    <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
      {items.map((e, i) => (
        <div key={e.t.id} className="group relative">
          <TitleCard t={e.t} index={i} />
          <div className="mt-1 flex items-center gap-2 px-0.5 text-xs text-silver">
            {e.watched && <span className="text-lavender">✓ Watched</span>}
            {e.rating !== null && <span className="tabular-nums">★ {e.rating / 2}</span>}
            {e.note && <span title={e.note} className="truncate">✎ {e.note}</span>}
          </div>
          {onRemove && (
            <button onClick={() => onRemove(e.t.id)} aria-label={`Remove ${e.t.title}`}
              className="absolute right-2 top-2 rounded-full bg-obsidian/80 px-2.5 py-1 text-xs text-ivory opacity-0
                         backdrop-blur transition group-hover:opacity-100 focus:opacity-100">
              Remove
            </button>
          )}
        </div>
      ))}
    </div>
  )
}
