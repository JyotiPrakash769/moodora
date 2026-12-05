import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { api, type TitleState } from '../api'
import { useToken } from '../session'

const pill = `inline-flex items-center gap-2 rounded-full border px-4 py-2.5 text-sm font-semibold transition
  active:scale-[0.97] disabled:opacity-60`

/** Save, watched, rating, lists and a private note for one title. */
export function LibraryActions({ titleId }: { titleId: string }) {
  const token = useToken()
  if (!token) {
    return (
      <Link to={`/signin?next=/title/${titleId}`}
        className={`${pill} border-white/10 bg-ivory text-obsidian hover:scale-[1.02]`}>
        <BookmarkIcon filled={false} /> Sign in to save
      </Link>
    )
  }
  return <Signed titleId={titleId} token={token} />
}

function Signed({ titleId, token }: { titleId: string; token: string }) {
  const qc = useQueryClient()
  const key = ['state', token, titleId]
  const state = useQuery({ queryKey: key, queryFn: () => api.titleState(titleId) })
  const lists = useQuery({ queryKey: ['watchlist', token, 'lists'], queryFn: api.lists })
  const change = useMutation({
    mutationFn: (fn: () => Promise<TitleState>) => fn(),
    onSuccess: (s) => {
      qc.setQueryData(key, s)
      for (const k of ['watchlist', 'forYou', 'watched', 'feelsLike', 'hiddenGems']) qc.invalidateQueries({ queryKey: [k] })
    },
  })
  const s = state.data
  const busy = !s || change.isPending

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <button disabled={busy} aria-pressed={!!s?.inWatchlist}
          onClick={() => change.mutate(() => s!.inWatchlist ? api.unsave(titleId) : api.save(titleId))}
          className={`${pill} ${s?.inWatchlist ? 'border-lavender/40 bg-lavender/15 text-ivory'
            : 'border-white/10 bg-ivory text-obsidian hover:scale-[1.02]'}`}>
          <BookmarkIcon filled={!!s?.inWatchlist} /> {s?.inWatchlist ? 'Saved' : 'Save to watchlist'}
        </button>
        <button disabled={busy} aria-pressed={!!s?.watched}
          onClick={() => change.mutate(() => api.setWatched(titleId, !s!.watched))}
          className={`${pill} ${s?.watched ? 'border-lavender/40 bg-lavender/15 text-ivory' : 'border-white/10 text-silver hover:text-ivory'}`}>
          <CheckIcon /> {s?.watched ? 'Watched' : 'Mark watched'}
        </button>
        {lists.data && lists.data.length > 1 && s && (
          <ListMenu lists={lists.data.filter((l) => !l.isDefault)} inLists={s.lists} disabled={busy}
            onToggle={(id, on) => change.mutate(() => on ? api.save(titleId, id) : api.unsave(titleId, id))} />
        )}
      </div>

      <AnimatePresence initial={false}>
        {s?.watched && (
          <motion.div initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: 'auto' }}
            exit={{ opacity: 0, height: 0 }} className="overflow-hidden">
            <div className="flex items-center gap-3 pt-1">
              <span className="text-sm text-silver">Your rating</span>
              <Stars value={s.rating} disabled={busy}
                onChange={(v) => change.mutate(() => api.rate(titleId, v === s.rating ? null : v))} />
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {s && <NoteField key={s.note ?? ''} initial={s.note ?? ''}
        onSave={(note) => change.mutate(() => api.setNote(titleId, note))} saving={change.isPending} />}
      {change.isError && <p role="alert" className="text-sm text-rose-300">{change.error.message}</p>}
    </div>
  )
}

/** Five stars, half steps: the left half of a star is an odd score out of ten. Tap your current rating to clear it. */
export function Stars({ value, onChange, disabled }: { value: number | null; onChange: (v: number) => void; disabled?: boolean }) {
  const [hover, setHover] = useState<number | null>(null)
  const shown = hover ?? value ?? 0
  return (
    <div className="flex" role="group" aria-label="Rating" onMouseLeave={() => setHover(null)}>
      {[1, 2, 3, 4, 5].map((star) => {
        const fill = Math.max(0, Math.min(2, shown - (star - 1) * 2)) // 0, 1 (half) or 2 (full)
        return (
          <span key={star} className="relative h-7 w-7">
            <StarIcon fill={fill} />
            {[star * 2 - 1, star * 2].map((v, half) => (
              <button key={v} type="button" disabled={disabled} aria-label={`${v / 2} of 5 stars`} aria-pressed={value === v}
                onMouseEnter={() => setHover(v)} onFocus={() => setHover(v)} onBlur={() => setHover(null)}
                onClick={() => onChange(v)}
                className={`absolute inset-y-0 w-1/2 ${half ? 'right-0' : 'left-0'} cursor-pointer`} />
            ))}
          </span>
        )
      })}
      {value !== null && <span className="ml-2 self-center text-sm tabular-nums text-silver">{value / 2}</span>}
    </div>
  )
}

function NoteField({ initial, onSave, saving }: { initial: string; onSave: (s: string) => void; saving: boolean }) {
  const [text, setText] = useState(initial)
  const [open, setOpen] = useState(!!initial)
  const dirty = text.trim() !== initial.trim()
  if (!open) {
    return <button onClick={() => setOpen(true)} className="text-sm text-lavender hover:text-ivory">+ Add a private note</button>
  }
  return (
    <div className="max-w-xl space-y-2">
      <textarea value={text} onChange={(e) => setText(e.target.value)} maxLength={2000} rows={2} autoFocus={!initial}
        aria-label="Private note"
        placeholder="Only you can see this. “Watch with Dad”, “recommended by Priya”…"
        className="w-full resize-y rounded-2xl border border-white/10 bg-graphite px-4 py-3 text-sm text-ivory
                   placeholder:text-silver/60 focus:border-lavender/60 focus:outline-none" />
      {dirty && (
        <button disabled={saving} onClick={() => onSave(text)}
          className="rounded-full bg-white/10 px-4 py-1.5 text-sm font-semibold text-ivory hover:bg-white/15">
          {text.trim() ? 'Save note' : 'Remove note'}
        </button>
      )}
    </div>
  )
}

function ListMenu({ lists, inLists, onToggle, disabled }: {
  lists: { id: string; name: string }[]; inLists: string[]; onToggle: (id: string, on: boolean) => void; disabled: boolean
}) {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!open) return
    const close = (e: MouseEvent) => { if (!ref.current?.contains(e.target as Node)) setOpen(false) }
    document.addEventListener('mousedown', close)
    return () => document.removeEventListener('mousedown', close)
  }, [open])
  return (
    <div ref={ref} className="relative">
      <button onClick={() => setOpen((o) => !o)} aria-expanded={open}
        className={`${pill} border-white/10 text-silver hover:text-ivory`}>Lists ▾</button>
      <AnimatePresence>
        {open && (
          <motion.ul initial={{ opacity: 0, y: -4 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -4 }}
            className="absolute left-0 z-20 mt-2 min-w-48 space-y-0.5 rounded-2xl border border-white/10 bg-graphite p-1.5 shadow-2xl">
            {lists.map((l) => {
              const on = inLists.includes(l.id)
              return (
                <li key={l.id}>
                  <button disabled={disabled} onClick={() => onToggle(l.id, !on)}
                    className="flex w-full items-center justify-between gap-4 rounded-xl px-3 py-2 text-left text-sm hover:bg-white/5">
                    {l.name}<span className={on ? 'text-lavender' : 'text-transparent'}>✓</span>
                  </button>
                </li>
              )
            })}
          </motion.ul>
        )}
      </AnimatePresence>
    </div>
  )
}

function BookmarkIcon({ filled }: { filled: boolean }) {
  return (
    <svg viewBox="0 0 24 24" className="h-4 w-4" fill={filled ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2" aria-hidden>
      <path d="M6 3h12v18l-6-4-6 4z" strokeLinejoin="round" />
    </svg>
  )
}

function CheckIcon() {
  return (
    <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden>
      <path d="M5 12.5l4.5 4.5L19 7" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

function StarIcon({ fill }: { fill: number }) {
  const id = `half-${fill}`
  return (
    <svg viewBox="0 0 24 24" className="pointer-events-none h-7 w-7" aria-hidden>
      <defs>
        <linearGradient id={id}>
          <stop offset={`${fill * 50}%`} stopColor="var(--color-lavender)" />
          <stop offset={`${fill * 50}%`} stopColor="transparent" />
        </linearGradient>
      </defs>
      <path d="M12 3.5l2.6 5.3 5.9.9-4.2 4.1 1 5.8L12 16.9l-5.3 2.7 1-5.8L3.5 9.7l5.9-.9z"
        fill={`url(#${id})`} stroke={fill ? 'var(--color-lavender)' : 'var(--color-silver)'} strokeWidth="1.3" strokeLinejoin="round" />
    </svg>
  )
}
