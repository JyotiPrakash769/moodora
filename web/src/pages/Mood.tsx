import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useState } from 'react'
import { Link } from 'react-router'
import { api, type MoodInterpretation, type Recommendation, type RecommendResult, type Signal } from '../api'
import { Orb, type OrbState } from '../components/Orb'
import { Poster } from '../components/Poster'
import { countryName, languageName, typeLabel } from '../format'
import { useToken } from '../session'

const EXAMPLES = [
  'I had a terrible day. I want something comforting.',
  'A suspenseful thriller with an unpredictable ending.',
  'A light-hearted Korean drama with a happy ending.',
  'Something that makes me feel motivated.',
]

function Understanding({ m }: { m: MoodInterpretation }) {
  const chips = [
    m.current_mood && `Feeling ${m.current_mood}`,
    m.desired_mood && `Want to feel ${m.desired_mood}`,
    m.content_type !== 'any' && m.content_type,
    ...m.genres,
    ...m.countries.map((c) => countryName(c)),
    ...m.languages.map((l) => languageName(l)),
    m.intensity && `${m.intensity} intensity`,
    m.ending !== 'any' && `${m.ending} ending`,
    ...m.avoid.map((a) => `Avoid ${a}`),
  ].filter(Boolean) as string[]
  return (
    <div className="flex flex-wrap justify-center gap-2">
      {chips.map((c, i) => (
        <motion.span key={c} initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }}
          transition={{ delay: i * 0.05 }}
          className="rounded-full border border-lavender/25 bg-lavender/10 px-3 py-1 text-sm capitalize text-ivory">
          {c}
        </motion.span>
      ))}
    </div>
  )
}

function Pick({ r, note, index, sessionId, signedIn, onDismiss }: {
  r: Recommendation; note?: string; index: number; sessionId: string | null; signedIn: boolean; onDismiss: () => void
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
      for (const k of ['watchlist', 'state', 'forYou']) qc.invalidateQueries({ queryKey: [k] })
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
        <AnimatePresence mode="wait" initial={false}>
          <motion.p key={note ? 'ai' : 'template'} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            transition={{ duration: 0.35 }} className="text-[15px] leading-relaxed text-ivory/90">
            {note ?? r.explanation}
          </motion.p>
        </AnimatePresence>
        {r.feel.length > 0 && (
          <p className="text-xs text-silver" title={r.feelVerified ? 'Verified emotional profile'
            : 'VibeAI’s interpretation of the title’s feel, not a verified fact'}>
            Feels {r.feel.join(' · ')}{!r.feelVerified && <span className="text-silver/60"> · interpretation</span>}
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

function Results({ result, signedIn }: { result: RecommendResult; signedIn: boolean }) {
  const [hidden, setHidden] = useState<Set<string>>(new Set())
  const shown = result.items.filter((r) => !hidden.has(r.title.id))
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
      {result.note && <p className="text-center text-silver">{result.note}</p>}
      <ul className="space-y-4">
        <AnimatePresence initial={false}>
          {shown.map((r, i) => (
            <Pick key={r.title.id} r={r} note={notes.data?.explanations[r.title.id]} index={i} sessionId={result.sessionId} signedIn={signedIn}
              onDismiss={() => setHidden((h) => new Set(h).add(r.title.id))} />
          ))}
        </AnimatePresence>
      </ul>
      {shown.length === 0 && result.items.length > 0 && (
        <p className="text-center text-silver">That’s all of them. Try describing it another way.</p>
      )}
      <p className="text-center text-xs text-silver/70">
        {result.personalised ? 'Shaped by your preferences and feedback. ' : ''}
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

  const state: OrbState = recommend.isPending ? 'processing' : r ? 'responding' : text ? 'listening' : 'idle'
  const submit = (value = text) => {
    const v = value.trim()
    if (!v || recommend.isPending) return
    const full = clarifying && asked ? `${asked} ${v}` : v
    setAsked(full)
    recommend.mutate(full)
    if (clarifying) setText('')
  }

  return (
    <div className="-mx-6 -mt-8 min-h-[80dvh] bg-[radial-gradient(60%_50%_at_50%_20%,#7662c922,transparent)] px-6 pb-10 pt-10">
      <div className="mx-auto flex max-w-2xl flex-col items-center gap-8 text-center">
        <Orb state={state} size={r ? 130 : 220} />
        <AnimatePresence mode="wait">
          {!r && (
            <motion.div key="intro" exit={{ opacity: 0, y: -8 }} className="space-y-2">
              <h1 className="font-serif text-3xl md:text-4xl">How are you feeling?</h1>
              <p className="text-silver">Or tell me how you’d like to feel. No spoilers, ever.</p>
            </motion.div>
          )}
        </AnimatePresence>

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
              className="min-w-0 flex-1 bg-transparent text-ivory placeholder:text-silver/60 focus:outline-none" />
            <button disabled={!text.trim() || recommend.isPending}
              className="rounded-full bg-ivory px-5 py-2.5 text-sm font-semibold text-obsidian transition
                         enabled:hover:scale-[1.03] disabled:opacity-40">
              {recommend.isPending ? 'Thinking…' : clarifying ? 'Answer' : 'Find'}
            </button>
          </div>
        </form>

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
      </div>

      {r && !clarifying && <Results key={recommend.submittedAt} result={r} signedIn={!!token} />}
    </div>
  )
}
