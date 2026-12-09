import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { api, type DiscoverHit, type DiscoverPerson } from '../api'
import { Poster } from '../components/Poster'
import { GridSkeleton } from '../components/Skeleton'
import { Status } from '../components/Status'
import { TitleCard } from '../components/TitleCard'
import { countryName, typeLabel } from '../format'

const RECENT_KEY = 'moodora.discover.recent'
const EXAMPLES = ['intersteller', 'dicaprio dream', 'man stranded on mars', 'kimi no na wa', 'hospital k-drama', 'miyazaki']

/** Recent searches stay on this device only. */
function useRecent() {
  const [recent, setRecent] = useState<string[]>(() => {
    try { return JSON.parse(localStorage.getItem(RECENT_KEY) ?? '[]') } catch { return [] }
  })
  const save = (next: string[]) => {
    setRecent(next)
    try { localStorage.setItem(RECENT_KEY, JSON.stringify(next)) } catch { /* private mode */ }
  }
  return {
    recent,
    add: (q: string) => save([q, ...recent.filter((r) => r.toLowerCase() !== q.toLowerCase())].slice(0, 8)),
    clear: () => save([]),
  }
}

function useDebounced<T>(value: T, ms: number) {
  const [v, setV] = useState(value)
  useEffect(() => {
    const id = setTimeout(() => setV(value), ms)
    return () => clearTimeout(id)
  }, [value, ms])
  return v
}

const meta = (h: DiscoverHit) => [h.title.year, typeLabel(h.title.type), countryName(h.title.country)].filter(Boolean).join(' · ')

/** The typed part in the title, so people see why a prediction was offered. */
function Highlight({ text, typed }: { text: string; typed: string }) {
  const i = typed ? text.toLowerCase().indexOf(typed.toLowerCase()) : -1
  if (i < 0) return <>{text}</>
  return <>{text.slice(0, i)}<mark className="bg-transparent font-bold text-lavender">{text.slice(i, i + typed.length)}</mark>{text.slice(i + typed.length)}</>
}

export function Discover() {
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const [draft, setDraft] = useState(q)
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  const input = useRef<HTMLInputElement>(null)
  const navigate = useNavigate()
  const listId = useId()
  const { recent, add, clear } = useRecent()

  // Back/forward and chips change the query in the URL; the box follows.
  const [shownQ, setShownQ] = useState(q)
  if (shownQ !== q) { setShownQ(q); setDraft(q) }

  const typed = useDebounced(draft.trim(), 120)
  const suggest = useQuery({
    queryKey: ['suggest', typed],
    queryFn: ({ signal }) => api.suggest(typed, signal),
    enabled: typed.length >= 2 && open,
    placeholderData: keepPreviousData,
    staleTime: 60_000,
  })
  const results = useQuery({
    queryKey: ['discover', q],
    queryFn: ({ signal }) => api.discover(q, signal),
    enabled: !!q,
    staleTime: 60_000,
  })

  const suggestions = draft.trim().length >= 2 ? suggest.data ?? [] : []
  const showList = open && suggestions.length > 0
  // Inline prediction: the rest of the top title, when what's typed is its start. Tab or → accepts it.
  const top = suggestions[0]?.title.title ?? ''
  // "dark kn" completes "The Dark Knight" too: a leading article may be left out.
  const completable = [top, top.replace(/^(the|a|an)\s+/i, '')]
    .find((c) => c.length > draft.length && c.toLowerCase().startsWith(draft.toLowerCase()))
  const ghost = draft && completable ? completable.slice(draft.length) : ''

  const run = (text: string) => {
    const t = text.trim()
    if (!t) return
    setOpen(false)
    setActive(-1)
    add(t)
    setParams({ q: t }, { replace: q !== '' })
    input.current?.blur()
  }
  const openTitle = (h: DiscoverHit) => {
    add(h.title.title)
    navigate(`/title/${h.title.id}`)
  }

  const onKey = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowDown' && suggestions.length) { e.preventDefault(); setOpen(true); setActive((a) => (a + 1) % suggestions.length) }
    else if (e.key === 'ArrowUp' && suggestions.length) { e.preventDefault(); setActive((a) => (a <= 0 ? suggestions.length - 1 : a - 1)) }
    else if ((e.key === 'Tab' || e.key === 'ArrowRight') && ghost && input.current?.selectionStart === draft.length) {
      e.preventDefault(); setDraft(draft + ghost)
    } else if (e.key === 'Escape') { setOpen(false); setActive(-1) }
    else if (e.key === 'Enter') {
      e.preventDefault()
      if (showList && active >= 0) openTitle(suggestions[active])
      else run(draft)
    }
  }

  const data = results.data
  const hasAny = !!data && (data.best || data.results.length || data.people.length)

  return (
    <div className="space-y-8">
      <div>
        <h1 className="font-serif text-4xl">Discover</h1>
        <p className="mt-2 text-silver">
          Type part of a name, misspell it, name an actor or director, or describe the story. Discover works out what you mean.
        </p>
      </div>

      <form role="search" onSubmit={(e) => { e.preventDefault(); run(draft) }} className="relative">
        <div className="relative">
          <svg aria-hidden viewBox="0 0 24 24" className="pointer-events-none absolute left-5 top-1/2 h-5 w-5 -translate-y-1/2 text-silver">
            <circle cx="11" cy="11" r="7" fill="none" stroke="currentColor" strokeWidth="2" />
            <path d="m20 20-3.5-3.5" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
          </svg>
          <input ref={input} value={draft} autoFocus={!q} type="search" enterKeyHint="search" spellCheck={false} autoComplete="off"
            role="combobox" aria-expanded={showList} aria-controls={listId} aria-autocomplete="both"
            aria-activedescendant={showList && active >= 0 ? `${listId}-${active}` : undefined}
            aria-label="Search for a title, a person or a story"
            placeholder="Interstellar, a misspelling, an actor, or “the one where…”"
            onChange={(e) => { setDraft(e.target.value); setOpen(true); setActive(-1) }}
            onFocus={() => setOpen(true)} onBlur={() => setTimeout(() => setOpen(false), 120)} onKeyDown={onKey}
            className="relative w-full rounded-2xl border border-white/10 bg-graphite/80 py-4 pl-13 pr-24 text-lg text-ivory
                       placeholder:text-silver/70 transition focus:border-lavender/50 focus:outline-none" />
          {ghost && (
            <div aria-hidden className="pointer-events-none absolute inset-0 z-10 flex items-center overflow-hidden whitespace-pre
                                        border border-transparent pl-13 pr-24 text-lg">
              <span className="invisible">{draft}</span><span className="text-silver/50">{ghost}</span>
            </div>
          )}
          <button type="submit" className="absolute right-2 top-1/2 -translate-y-1/2 rounded-xl bg-lavender/90 px-4 py-2 text-sm
                                           font-semibold text-obsidian transition hover:bg-lavender">Search</button>
        </div>
        {ghost && <p className="sr-only" aria-live="polite">Press Tab to complete {top}</p>}

        <AnimatePresence>
          {showList && (
            <motion.ul id={listId} role="listbox" aria-label="Predictions"
              initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
              className="absolute inset-x-0 top-full z-40 mt-2 overflow-hidden rounded-2xl border border-white/10 bg-graphite/95
                         p-1.5 shadow-2xl shadow-black/60 backdrop-blur-xl">
              {suggestions.map((h, i) => (
                <li key={h.title.id} id={`${listId}-${i}`} role="option" aria-selected={i === active}
                  onMouseDown={(e) => e.preventDefault()} onClick={() => openTitle(h)} onMouseEnter={() => setActive(i)}
                  className={`flex cursor-pointer items-center gap-3 rounded-xl px-2.5 py-2 transition-colors ${i === active ? 'bg-white/10' : ''}`}>
                  <Poster t={h.title} className="h-14 w-10 shrink-0 rounded-md" />
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-medium text-ivory"><Highlight text={h.title.title} typed={draft.trim()} /></p>
                    <p className="truncate text-xs text-silver">{meta(h)}</p>
                  </div>
                  {h.match !== 'title' && <span className="hidden max-w-[45%] truncate text-xs text-lavender/90 sm:block">{h.why}</span>}
                </li>
              ))}
              <li role="option" aria-selected={false} onMouseDown={(e) => e.preventDefault()} onClick={() => run(draft)}
                className="cursor-pointer rounded-xl px-3 py-2.5 text-sm text-silver hover:bg-white/5">
                See everything for “<span className="text-ivory">{draft.trim()}</span>” →
              </li>
            </motion.ul>
          )}
        </AnimatePresence>
      </form>

      {!q && (
        <div className="space-y-6">
          {recent.length > 0 && (
            <section className="space-y-3" aria-label="Recent searches">
              <div className="flex items-baseline justify-between">
                <h2 className="text-sm font-semibold uppercase tracking-wider text-silver">Recent</h2>
                <button onClick={clear} className="text-xs text-silver hover:text-ivory">Clear</button>
              </div>
              <div className="flex flex-wrap gap-2">
                {recent.map((r) => <Chip key={r} onClick={() => run(r)}>{r}</Chip>)}
              </div>
            </section>
          )}
          <section className="space-y-3" aria-label="Try">
            <h2 className="text-sm font-semibold uppercase tracking-wider text-silver">Try</h2>
            <div className="flex flex-wrap gap-2">
              {EXAMPLES.map((r) => <Chip key={r} onClick={() => { setDraft(r); run(r) }}>{r}</Chip>)}
            </div>
          </section>
          <p className="text-sm text-silver">
            Prefer to browse by country, language or genre? <Link to="/explore" className="text-lavender hover:underline">Explore the catalogue →</Link>
          </p>
        </div>
      )}

      {q && (
        <div className="space-y-8">
          <Status query={results} loading={<GridSkeleton />} />
          {data && data.correction && data.correction.toLowerCase() !== q.toLowerCase() && (
            <p className="text-silver">Showing results for <span className="font-semibold text-ivory">{data.correction}</span></p>
          )}
          {data && !hasAny && (
            <div className="rounded-3xl border border-white/10 bg-graphite/60 p-6 text-silver">
              <p className="font-semibold text-ivory">Nothing found for “{q}”.</p>
              <p className="mt-1 text-sm">Try fewer words, another name it's known by, or describe what happens in it.</p>
            </div>
          )}
          {data?.best && <BestMatch hit={data.best} />}
          {data && data.people.length > 0 && <People people={data.people} onPick={(name) => { setDraft(name); run(name) }} />}
          {data && data.results.length > 0 && (
            <section className="space-y-4" aria-label={data.best ? 'More results' : 'Results'}>
              {data.best && <h2 className="text-lg font-semibold tracking-tight">More results</h2>}
              <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {data.results.map((h, i) => (
                  <div key={h.title.id}>
                    <TitleCard t={h.title} index={i} />
                    {h.match !== 'title' && <p className="mt-1 truncate px-0.5 text-xs text-lavender/90">{h.why}</p>}
                  </div>
                ))}
              </div>
            </section>
          )}
        </div>
      )}
    </div>
  )
}

function Chip({ children, onClick }: { children: React.ReactNode; onClick: () => void }) {
  return (
    <button onClick={onClick} className="rounded-full border border-white/10 bg-graphite/70 px-4 py-2 text-sm text-ivory transition
                                         hover:border-lavender/40 hover:bg-white/5">{children}</button>
  )
}

function BestMatch({ hit }: { hit: DiscoverHit }) {
  return (
    <motion.section aria-label="Best match" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.4, ease: [0.22, 1, 0.36, 1] }}>
      <Link to={`/title/${hit.title.id}`}
        className="group flex gap-5 rounded-3xl border border-white/10 bg-gradient-to-br from-violet/20 via-graphite/70 to-graphite/40
                   p-4 transition hover:border-lavender/40 sm:gap-7 sm:p-6">
        <Poster t={hit.title} size="full" eager className="aspect-[2/3] w-28 shrink-0 rounded-2xl sm:w-40" />
        <div className="flex min-w-0 flex-col justify-center gap-2">
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-lavender">Best match</p>
          <h2 className="font-serif text-3xl leading-tight sm:text-4xl">{hit.title.title}</h2>
          {hit.title.originalTitle !== hit.title.title && <p className="text-silver">{hit.title.originalTitle}</p>}
          <p className="text-sm text-silver">{meta(hit)}</p>
          {hit.match !== 'title' && hit.match !== 'spelling' && <p className="text-sm text-lavender/90">{hit.why}</p>}
          <span className="mt-2 w-fit rounded-full bg-white/10 px-4 py-2 text-sm font-semibold text-ivory transition group-hover:bg-white/15">
            Open →
          </span>
        </div>
      </Link>
    </motion.section>
  )
}

const ROLE: Record<string, string> = { cast: 'Actor', director: 'Director', creator: 'Creator', writer: 'Writer', producer: 'Producer' }

function People({ people, onPick }: { people: DiscoverPerson[]; onPick: (name: string) => void }) {
  return (
    <section className="space-y-3" aria-label="People">
      <h2 className="text-lg font-semibold tracking-tight">People</h2>
      <div className="flex flex-wrap gap-3">
        {people.map((p) => (
          <button key={p.name} onClick={() => onPick(p.name)}
            className="rounded-2xl border border-white/10 bg-graphite/70 px-4 py-3 text-left transition hover:border-lavender/40">
            <p className="font-semibold text-ivory">{p.name}</p>
            <p className="text-xs text-silver">
              {p.roles.map((r) => ROLE[r] ?? r).join(', ')} · {p.titles} {p.titles === 1 ? 'title' : 'titles'}
            </p>
            {p.knownFor.length > 0 && <p className="mt-1 max-w-xs truncate text-xs text-silver/80">{p.knownFor.join(', ')}</p>}
          </button>
        ))}
      </div>
    </section>
  )
}
