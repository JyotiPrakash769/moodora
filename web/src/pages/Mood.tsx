import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useCallback, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useSpeech, useVoice, voiceSupported } from '../voice'
import { api, type MoodInterpretation, type Recommendation, type RecommendResult, type Signal } from '../api'
import { Orb, type OrbState } from '../components/Orb'
import { Poster } from '../components/Poster'
import { countryName, languageName, typeLabel } from '../format'
import { useToken } from '../session'
import { SIDE } from '../components/sides'
import { Together } from './Couple'

const EXAMPLES = [
  'I had a terrible day. I want something comforting.',
  'A suspenseful thriller with an unpredictable ending.',
  'A light-hearted Korean drama with a happy ending.',
  'Something that makes me feel motivated.',
]

const WISH_VERBS = new Set(['laugh', 'cry', 'relax', 'unwind', 'smile', 'think', 'escape', 'switch off', 'zone out',
  'rest', 'chill', 'swoon', 'be scared', 'be moved', 'be inspired'])

/** "Want to feel hopeful", or "Want to laugh" when the wish is an action rather than a feeling. */
function wish(desired: string) {
  const d = desired.trim().toLowerCase().replace(/^to /, '').replace(/^feel /, '')
  return WISH_VERBS.has(d) ? `Want to ${d}` : `Want to feel ${d}`
}

export function Understanding({ m, align = 'center', max = 99 }: {
  m: MoodInterpretation; align?: 'center' | 'start'; max?: number
}) {
  const chips = [
    m.current_mood && `Feeling ${m.current_mood}`,
    m.desired_mood && wish(m.desired_mood),
    m.content_type !== 'any' && m.content_type,
    ...m.genres,
    ...m.countries.map((c) => countryName(c)),
    ...m.languages.map((l) => languageName(l)),
    m.intensity && `${m.intensity} intensity`,
    m.ending !== 'any' && `${m.ending} ending`,
    ...m.avoid.map((a) => `Avoid ${a}`),
    m.max_minutes && `Up to ${m.max_minutes} min`,
    m.hidden_gems && 'Hidden gems',
  ].filter(Boolean) as string[]
  const more = chips.length - max
  return (
    <div className={`flex flex-wrap gap-2 ${align === 'center' ? 'justify-center' : 'justify-start'}`}>
      {chips.slice(0, max).map((c, i) => (
        <motion.span key={c} initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }}
          transition={{ delay: i * 0.05 }}
          className="rounded-full border border-lavender/25 bg-lavender/10 px-3 py-1 text-sm capitalize text-ivory">
          {c}
        </motion.span>
      ))}
      {more > 0 && <span className="px-1 py-1 text-sm text-silver" title={chips.slice(max).join(', ')}>+{more} more</span>}
    </div>
  )
}

/** Couple Mode: whom a pick suits, and whose colours to show. */
export type Lean = { label: string; dots: readonly ('first' | 'second')[] }

function Pick({ r, note, index, sessionId, signedIn, onDismiss, lean }: {
  r: Recommendation; note?: string; index: number; sessionId: string | null; signedIn: boolean; onDismiss: () => void; lean?: Lean
}) {
  const qc = useQueryClient()
  const [saved, setSaved] = useState(r.saved)
  const [liked, setLiked] = useState(false)
  const t = r.title
  const send = (signal: Signal, undo = false) => api.feedback(t.id, signal, sessionId, undo).catch(() => undefined)
  const save = useMutation({
    mutationFn: () => (saved ? api.unsave(t.id) : api.save(t.id)),
    onMutate: () => setSaved((s) => !s),
    onSuccess: () => {
      if (!saved) send('saved')
      for (const k of ['watchlist', 'state', 'forYou', 'feelsLike', 'hiddenGems']) qc.invalidateQueries({ queryKey: [k] })
    },
    onError: () => setSaved((s) => !s),
  })
  const btn = 'rounded-full border px-3.5 py-1.5 text-sm transition active:scale-95'

  return (
    <motion.li layout initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0, x: -40, transition: { duration: 0.25 } }}
      transition={{ delay: Math.min(index, 8) * 0.07, duration: 0.45, ease: [0.22, 1, 0.36, 1] }}
      className="flex gap-4 rounded-3xl border border-white/5 bg-graphite/60 p-3 sm:gap-5 sm:p-4">
      <Link to={`/title/${t.id}`} className="w-24 shrink-0 sm:w-32">
        <Poster t={t} className="aspect-[2/3] w-full rounded-2xl" />
      </Link>
      <div className="flex min-w-0 flex-1 flex-col gap-2 py-1">
        <div>
          <Link to={`/title/${t.id}`} className="font-serif text-xl leading-tight text-ivory hover:text-lavender sm:text-2xl">
            {t.title}
          </Link>
          <p className="text-sm text-silver">
            {[t.year, typeLabel(t.type), countryName(t.country), languageName(t.language)].filter(Boolean).join(' · ')}
          </p>
        </div>
        {lean && (
          <p className="flex items-center gap-2 text-xs font-semibold text-ivory/90">
            <span aria-hidden className="flex -space-x-1">
              {lean.dots.map((d) => <span key={d} className={`size-2.5 rounded-full ring-2 ring-graphite ${SIDE[d].dot}`} />)}
            </span>
            {lean.label}
          </p>
        )}
        <AnimatePresence mode="wait" initial={false}>
          <motion.p key={note ? 'ai' : 'template'} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            transition={{ duration: 0.35 }} className="text-[15px] leading-relaxed text-ivory/90">
            {note ?? r.explanation}
          </motion.p>
        </AnimatePresence>
        {r.because && <p className="text-xs text-lavender">Because you enjoyed {r.because}</p>}
        {r.feel.length > 0 && (
          <p className="text-xs text-silver" title={r.feelVerified ? 'Verified emotional profile'
            : 'VibeAI’s interpretation of the title’s feel, not a verified fact'}>
            Feels {r.feel.join(' · ')}{!r.feelVerified && <span className="text-silver"> · interpretation</span>}
          </p>
        )}
        <div className="mt-auto flex flex-wrap gap-2 pt-1">
          {signedIn ? (
            <button onClick={() => save.mutate()} aria-pressed={saved}
              className={`${btn} ${saved ? 'border-lavender/50 bg-lavender/15 text-ivory' : 'border-transparent bg-ivory font-semibold text-obsidian'}`}>
              {saved ? '✓ Saved' : 'Save'}
            </button>
          ) : (
            <Link to="/signin?next=/mood" className={`${btn} border-transparent bg-ivory font-semibold text-obsidian`}>Sign in to save</Link>
          )}
          <button aria-pressed={liked} onClick={() => { send('like', liked); setLiked(!liked) }}
            className={`${btn} ${liked ? 'border-lavender/50 bg-lavender/15 text-ivory' : 'border-white/10 text-silver hover:text-ivory'}`}>
            {liked ? '♥ More like this' : '♡ More like this'}
          </button>
          <button onClick={() => { send('not_my_mood'); onDismiss() }}
            className={`${btn} border-white/10 text-silver hover:text-ivory`}>
            Not my mood
          </button>
        </div>
      </div>
    </motion.li>
  )
}

type Shown = Omit<RecommendResult, 'interpretation' | 'semantic'>

export function Results({ result, signedIn, lean, footer }: {
  result: Shown; signedIn: boolean; lean?: (r: Recommendation) => Lean; footer?: string
}) {
  const [hidden, setHidden] = useState<Set<string>>(new Set())
  const shown = result.items.filter((r) => !hidden.has(r.title.id))
  const speech = useSpeech()
  // Model-written notes follow the results; the instant profile-based notes stay if the model is busy.
  const top = result.items.slice(0, 6).map((r) => r.title.id)
  const notes = useQuery({
    queryKey: ['explain', result.sessionId ?? result.want, ...top],
    queryFn: () => api.explain(result.want!, top),
    enabled: !!result.want && top.length > 0,
    staleTime: Infinity, retry: false,
  })
  return (
    <section className="mx-auto mt-12 max-w-3xl space-y-5">
      <p className="sr-only" aria-live="polite">{shown.length ? `${shown.length} picks found` : 'No picks found'}</p>
      {result.note && <p className="text-center text-silver">{result.note}</p>}
      {speech.supported && shown.length > 0 && (
        <div className="flex justify-center">
          <button onClick={() => speech.speaking ? speech.stop() : speech.speak(shown.slice(0, 3).map((r) =>
            `${r.title.title}. ${notes.data?.explanations[r.title.id] ?? r.explanation}`))}
            aria-pressed={speech.speaking}
            className="rounded-full border border-white/10 px-4 py-1.5 text-sm text-silver transition hover:text-ivory active:scale-95">
            {speech.speaking ? '■ Stop reading' : '🔊 Read the top picks aloud'}
          </button>
        </div>
      )}
      <ul className="space-y-4">
        <AnimatePresence initial={false}>
          {shown.map((r, i) => (
            <Pick key={r.title.id} r={r} note={notes.data?.explanations[r.title.id]} index={i} sessionId={result.sessionId} signedIn={signedIn}
              onDismiss={() => setHidden((h) => new Set(h).add(r.title.id))} lean={lean?.(r)} />
          ))}
        </AnimatePresence>
      </ul>
      {shown.length === 0 && result.items.length > 0 && (
        <p className="text-center text-silver">That’s all of them. Try describing it another way.</p>
      )}
      <p className="text-center text-xs text-silver">
        {footer ?? (result.personalised ? 'Shaped by your taste: what you’ve rated, saved and reacted to. ' : '')}
        A title’s feel is VibeAI’s interpretation unless marked verified. Notes never include spoilers.
      </p>
    </section>
  )
}

export function Mood() {
  const token = useToken()
  const qc = useQueryClient()
  const [text, setText] = useState('')
  const [asked, setAsked] = useState('')   // what we sent, so a reply to a clarifying question builds on it
  const recommend = useMutation({
    mutationFn: (text: string) => api.recommend(text),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['moodHistory'] }),
  })
  const history = useQuery({ queryKey: ['moodHistory', token], queryFn: api.moodHistory, enabled: !!token })
  const forget = useMutation({
    mutationFn: api.forgetMood,
    onSuccess: () => qc.invalidateQueries({ queryKey: ['moodHistory'] }),
  })
  const r = recommend.data
  const m = r?.interpretation
  const clarifying = !!m?.clarification
  const canSpeak = voiceSupported()
  const submitLatest = useRef<(t: string) => void>(() => undefined)
  const heard = useCallback((t: string) => { setText(t); submitLatest.current(t) }, [])
  const voice = useVoice(api.transcribe, heard)
  const [params, setParams] = useSearchParams()
  const together = params.get('together') === '1'
  const [coupleState, setCoupleState] = useState<OrbState>('idle')

  const soloState: OrbState = recommend.isPending || voice.state === 'transcribing' ? 'processing'
    : voice.state === 'recording' || (!r && text) ? 'listening' : r ? 'responding' : 'idle'
  const submit = (value = text) => {
    const v = value.trim()
    if (!v || recommend.isPending) return
    const full = clarifying && asked ? `${asked} ${v}` : v
    setAsked(full)
    recommend.mutate(full)
    if (clarifying) setText('')
  }
  submitLatest.current = submit // the transcript arrives later; submit with the state as it is then
  const state = together ? coupleState : soloState
  const shrunk = together ? coupleState === 'responding' || coupleState === 'processing' : !!r

  return (
    <div className="-mx-4 -mt-8 min-h-[80dvh] bg-[radial-gradient(60%_50%_at_50%_20%,#7662c922,transparent)] px-4 pb-10 pt-10 sm:-mx-6 sm:px-6">
      <div className="mx-auto flex max-w-2xl flex-col items-center gap-8 text-center">
        <Orb state={state} size={shrunk ? 130 : 220} />
        <div role="tablist" aria-label="Who’s watching" className="flex rounded-full border border-white/10 bg-graphite/70 p-1">
          {([[false, 'Just me'], [true, 'Together']] as const).map(([v, label]) => (
            <button key={label} role="tab" aria-selected={together === v}
              onClick={() => setParams(v ? { together: '1' } : {}, { replace: true })}
              className={`relative rounded-full px-5 py-2 text-sm font-semibold transition-colors
                ${together === v ? 'text-obsidian' : 'text-silver hover:text-ivory'}`}>
              {together === v && (
                <motion.span layoutId="mood-mode" className="absolute inset-0 rounded-full bg-ivory"
                  transition={{ type: 'spring', stiffness: 500, damping: 38 }} />
              )}
              <span className="relative">{label}</span>
            </button>
          ))}
        </div>
        <AnimatePresence mode="wait">
          {!shrunk && (
            <motion.div key={together ? 'intro-together' : 'intro'} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -8 }} className="space-y-2">
              <h1 className="font-serif text-3xl md:text-4xl">{together ? 'Watching together?' : 'How are you feeling?'}</h1>
              <p className="text-silver">{together ? 'Each of you says how you feel. I’ll find something that works for both.'
                : 'Or tell me how you’d like to feel. No spoilers, ever.'}</p>
            </motion.div>
          )}
        </AnimatePresence>

        {together ? <Together signedIn={!!token} onState={setCoupleState} /> : <>

        {m && (
          <div className="w-full space-y-4">
            <p className="text-sm text-silver">Here’s what I understood</p>
            <Understanding m={m} />
            {m.clarification && <p className="font-serif text-2xl">{m.clarification}</p>}
          </div>
        )}

        <form className="w-full" onSubmit={(e) => { e.preventDefault(); submit() }}>
          <div className="flex items-center gap-2 rounded-full border border-white/10 bg-graphite/80 p-2 pl-6
                          backdrop-blur focus-within:border-lavender/50">
            <input value={text} onChange={(e) => setText(e.target.value)} maxLength={2000}
              aria-label={clarifying ? 'Your answer' : 'Describe your mood'}
              placeholder={clarifying ? 'Your answer…' : 'I’m lonely and want something hopeful…'}
              className="min-w-0 flex-1 bg-transparent text-ivory placeholder:text-silver/90 focus:outline-none" />
            {canSpeak && (
              <button type="button" disabled={recommend.isPending || voice.state === 'transcribing'}
                onClick={() => (voice.state === 'recording' ? voice.stop() : voice.start())}
                aria-label={voice.state === 'recording' ? 'Stop recording' : 'Speak instead'}
                aria-pressed={voice.state === 'recording'}
                style={voice.state === 'recording' ? { boxShadow: `0 0 0 ${4 + voice.level * 10}px #b9a7ff33` } : undefined}
                className={`grid size-10 shrink-0 place-items-center rounded-full transition-[box-shadow,background-color] duration-100
                  disabled:opacity-40 ${voice.state === 'recording' ? 'bg-lavender text-obsidian' : 'text-silver hover:bg-white/5 hover:text-ivory'}`}>
                {voice.state === 'recording' ? (
                  <span className="size-3 rounded-sm bg-obsidian" />
                ) : voice.state === 'transcribing' ? (
                  <span className="size-4 animate-spin rounded-full border-2 border-silver border-t-transparent" />
                ) : (
                  <svg viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round">
                    <rect x="9" y="3" width="6" height="11" rx="3" /><path d="M5 11a7 7 0 0 0 14 0M12 18v3" />
                  </svg>
                )}
              </button>
            )}
            <button disabled={!text.trim() || recommend.isPending}
              className="rounded-full bg-ivory px-5 py-2.5 text-sm font-semibold text-obsidian transition
                         enabled:hover:scale-[1.03] disabled:opacity-40">
              {recommend.isPending ? 'Thinking…' : clarifying ? 'Answer' : 'Find'}
            </button>
          </div>
        </form>
        {(voice.state !== 'idle' || voice.error) && (
          <p role="status" className="-mt-5 text-sm text-silver">
            {voice.state === 'recording' ? `Listening… tap ■ when you’re done. Your voice becomes text on MOODORA’s server and is never stored.`
              : voice.state === 'transcribing' ? 'Turning that into words…' : voice.error}
          </p>
        )}

        {!r && !recommend.isPending && (
          <div className="space-y-5">
            <div className="flex flex-wrap justify-center gap-2">
              {EXAMPLES.map((e) => (
                <button key={e} onClick={() => { setText(e); submit(e) }}
                  className="rounded-full border border-white/10 px-3 py-1.5 text-sm text-silver transition hover:text-ivory">
                  {e}
                </button>
              ))}
            </div>
            {!!history.data?.length && (
              <div className="space-y-2">
                <p className="text-xs uppercase tracking-[0.25em] text-silver">Your recent moods</p>
                <div className="flex flex-wrap justify-center gap-2">
                  {history.data.slice(0, 6).map((h) => (
                    <span key={h.id} className="flex items-center rounded-full border border-lavender/20 bg-lavender/5 text-sm">
                      <button onClick={() => { setText(h.text); submit(h.text) }}
                        className="max-w-72 truncate py-1.5 pl-3 pr-1 text-ivory/90 hover:text-ivory">{h.text}</button>
                      <button onClick={() => forget.mutate(h.id)} aria-label={`Forget “${h.text}”`}
                        className="px-2.5 py-1.5 text-silver hover:text-ivory">×</button>
                    </span>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {r && !recommend.isPending && (
          <button onClick={() => { recommend.reset(); setText(''); setAsked('') }}
            className="text-sm text-silver underline-offset-4 hover:text-ivory hover:underline">
            Start over
          </button>
        )}

        {recommend.isError && (
          <p role="alert" className="text-silver">VibeAI is offline right now. It runs on the MOODORA server, which may be
            asleep. Try again in a little while.</p>
        )}
        </>}
      </div>

      {!together && recommend.isPending && <Placeholders />}
      {!together && r && !clarifying && !recommend.isPending && <Results key={recommend.submittedAt} result={r} signedIn={!!token} />}
    </div>
  )
}

/** While VibeAI thinks: three cards the shape of the picks to come. */
export function Placeholders() {
  return (
    <ul className="mx-auto mt-12 max-w-3xl space-y-4" aria-busy="true" aria-label="Finding picks">
      {[0, 1, 2].map((i) => (
        <li key={i} className="flex gap-4 rounded-3xl border border-white/5 bg-graphite/40 p-3 sm:gap-5 sm:p-4">
          <div className="skeleton aspect-[2/3] w-24 shrink-0 rounded-2xl bg-graphite/70 sm:w-32" />
          <div className="flex-1 space-y-3 py-1">
            <div className="skeleton h-6 w-1/2 rounded-full bg-graphite/70" />
            <div className="skeleton h-4 w-1/3 rounded-full bg-graphite/70" />
            <div className="skeleton h-4 w-5/6 rounded-full bg-graphite/70" />
          </div>
        </li>
      ))}
    </ul>
  )
}
