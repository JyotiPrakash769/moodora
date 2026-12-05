import { useMutation, useQuery } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useState } from 'react'
import { api, type MoodInterpretation } from '../api'
import { Orb, type OrbState } from '../components/Orb'
import { TitleGrid } from '../components/TitleCard'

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
    ...m.countries.map((c) => new Intl.DisplayNames(['en'], { type: 'region' }).of(c)),
    m.ending !== 'any' && `${m.ending} ending`,
    ...m.avoid.map((a) => `Avoid ${a}`),
  ].filter(Boolean) as string[]
  return (
    <div className="flex flex-wrap justify-center gap-2">
      {chips.map((c, i) => (
        <motion.span key={c} initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }}
          transition={{ delay: i * 0.06 }}
          className="rounded-full border border-lavender/25 bg-lavender/10 px-3 py-1 text-sm capitalize text-ivory">
          {c}
        </motion.span>
      ))}
    </div>
  )
}

export function Mood() {
  const [text, setText] = useState('')
  const interpret = useMutation({ mutationFn: api.interpret })
  const m = interpret.data
  const genre = m?.genres[0]
  // Only formats whose names match the catalogue's content_type exactly.
  const type = m && ['movie', 'drama', 'documentary', 'anime'].includes(m.content_type) ? m.content_type : undefined
  const candidates = useQuery({
    queryKey: ['mood-candidates', genre, type, m?.countries[0]],
    queryFn: () => api.titles({ genre, type, country: m?.countries[0] }),
    enabled: !!m && !m.clarification,
  })

  const state: OrbState = interpret.isPending ? 'processing' : m ? 'responding' : text ? 'listening' : 'idle'
  const submit = (value = text) => value.trim() && interpret.mutate(value.trim())

  return (
    <div className="-mx-6 -mt-8 min-h-[80dvh] bg-[radial-gradient(60%_50%_at_50%_20%,#7662c922,transparent)] px-6 pt-10">
      <div className="mx-auto flex max-w-2xl flex-col items-center gap-8 text-center">
        <Orb state={state} size={m ? 140 : 220} />
        <AnimatePresence mode="wait">
          {!m && (
            <motion.div key="intro" exit={{ opacity: 0, y: -8 }} className="space-y-2">
              <h1 className="font-serif text-3xl md:text-4xl">How are you feeling?</h1>
              <p className="text-silver">Or tell me how you’d like to feel. No spoilers, ever.</p>
            </motion.div>
          )}
        </AnimatePresence>

        <form className="w-full" onSubmit={(e) => { e.preventDefault(); submit() }}>
          <div className="flex items-center gap-2 rounded-full border border-white/10 bg-graphite/80 p-2 pl-6
                          backdrop-blur focus-within:border-lavender/50">
            <input value={text} onChange={(e) => setText(e.target.value)} maxLength={2000}
              aria-label="Describe your mood" placeholder="I’m lonely and want something hopeful…"
              className="min-w-0 flex-1 bg-transparent text-ivory placeholder:text-silver/60 focus:outline-none" />
            <button disabled={!text.trim() || interpret.isPending}
              className="rounded-full bg-ivory px-5 py-2.5 text-sm font-semibold text-obsidian transition
                         enabled:hover:scale-[1.03] disabled:opacity-40">
              {interpret.isPending ? 'Thinking…' : 'Find'}
            </button>
          </div>
        </form>

        {!m && !interpret.isPending && (
          <div className="flex flex-wrap justify-center gap-2">
            {EXAMPLES.map((e) => (
              <button key={e} onClick={() => { setText(e); submit(e) }}
                className="rounded-full border border-white/10 px-3 py-1.5 text-sm text-silver transition hover:text-ivory">
                {e}
              </button>
            ))}
          </div>
        )}

        {interpret.isError && (
          <p role="alert" className="text-silver">VibeAI is offline right now — it runs on the MOODORA server, which may be
            asleep. Try again in a little while.</p>
        )}

        {m && (
          <div className="w-full space-y-4">
            <p className="text-sm text-silver">Here’s what I understood</p>
            <Understanding m={m} />
            {m.clarification && <p className="font-serif text-xl">{m.clarification}</p>}
          </div>
        )}
      </div>

      {m && !m.clarification && candidates.data && (
        <section className="mx-auto mt-14 max-w-7xl space-y-4">
          <p className="text-xs uppercase tracking-[0.25em] text-silver">
            Early preview · emotional ranking arrives with the VibeAI MVP
          </p>
          <TitleGrid items={candidates.data.items.slice(0, 12)} />
        </section>
      )}
    </div>
  )
}
