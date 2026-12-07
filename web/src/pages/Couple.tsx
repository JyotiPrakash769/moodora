import { useMutation } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { api, type CouplePick, type Partner } from '../api'
import type { OrbState } from '../components/Orb'
import { SIDE } from '../components/sides'
import { Placeholders, Results, Understanding } from './Mood'

const EXAMPLES: [string, string][] = [
  ['Long week. I want something cosy and warm.', 'I want to laugh, but nothing silly.'],
  ['Something romantic, maybe Korean.', 'A thriller that keeps me guessing.'],
  ['We only have about 90 minutes.', 'Nothing sad tonight, please.'],
]


function nameOf(p: Partner, first: boolean) {
  return p.name.trim() || (first ? 'You' : 'Your partner')
}

function PersonCard({ which, value, onChange, question, disabled }: {
  which: 'first' | 'second'; value: Partner; onChange: (p: Partner) => void; question?: string | null; disabled: boolean
}) {
  const first = which === 'first'
  return (
    <div className={`flex flex-col gap-2 rounded-3xl border border-white/10 bg-graphite/80 p-4 text-left backdrop-blur transition ${SIDE[which].ring}`}>
      <label className="flex items-center gap-2">
        <span aria-hidden className={`size-2.5 rounded-full ${SIDE[which].dot}`} />
        <span className="sr-only">{first ? 'First person’s name' : 'Second person’s name'}</span>
        <input value={value.name} onChange={(e) => onChange({ ...value, name: e.target.value })} maxLength={30}
          placeholder={first ? 'You' : 'Your partner'} disabled={disabled}
          className="min-w-0 flex-1 bg-transparent text-sm font-semibold text-ivory placeholder:text-silver focus:outline-none" />
      </label>
      <textarea value={value.text} onChange={(e) => onChange({ ...value, text: e.target.value })} maxLength={1000} rows={3}
        aria-label={value.name.trim() ? `How ${value.name.trim()} feels` : first ? 'How you feel' : 'How your partner feels'} disabled={disabled}
        placeholder={first ? 'I’m tired and want something cosy…' : 'I want to laugh, nothing scary…'}
        className="w-full resize-none bg-transparent text-ivory placeholder:text-silver/90 focus:outline-none" />
      <AnimatePresence>
        {question && (
          <motion.p initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: 'auto' }} exit={{ opacity: 0, height: 0 }}
            role="status" className={`font-serif text-lg ${SIDE[which].text}`}>
            {question}
          </motion.p>
        )}
      </AnimatePresence>
    </div>
  )
}

/** Couple Mode (spec §5.4): each person says how they feel; the picks are titles that work for both. */
export function Together({ signedIn, onState }: { signedIn: boolean; onState: (s: OrbState) => void }) {
  const [a, setA] = useState<Partner>({ name: '', text: '' })
  const [b, setB] = useState<Partner>({ name: '', text: '' })
  const find = useMutation({ mutationFn: ({ a, b }: { a: Partner; b: Partner }) => api.couple(a, b) })
  const r = find.data
  const ready = !!a.text.trim() && !!b.text.trim()

  useEffect(() => {
    onState(find.isPending ? 'processing' : r && !r.clarification ? 'responding' : a.text || b.text ? 'listening' : 'idle')
  }, [find.isPending, r, a.text, b.text, onState])

  const submit = (x = a, y = b) => {
    if (!x.text.trim() || !y.text.trim() || find.isPending) return
    find.mutate({ a: { name: x.name.trim(), text: x.text.trim() }, b: { name: y.name.trim(), text: y.text.trim() } })
  }
  const lean = (p: CouplePick) => p.suits === 'both'
    ? { label: 'Suits you both', dots: ['first', 'second'] as const }
    : { label: `Leans towards ${p.suits === 'first' ? nameOf(a, true) : nameOf(b, false)}`, dots: [p.suits] as const }

  return (
    <div className="w-full space-y-6">
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); submit() }}>
        <div className="grid gap-3 sm:grid-cols-2">
          <PersonCard which="first" value={a} onChange={setA} disabled={find.isPending}
            question={r?.clarificationFor === 'first' ? r.clarification : null} />
          <PersonCard which="second" value={b} onChange={setB} disabled={find.isPending}
            question={r?.clarificationFor === 'second' ? r.clarification : null} />
        </div>
        <button disabled={!ready || find.isPending}
          className="rounded-full bg-ivory px-6 py-3 text-sm font-semibold text-obsidian transition enabled:hover:scale-[1.03]
                     enabled:active:scale-95 disabled:opacity-40">
          {find.isPending ? 'Finding something for both of you…' : 'Find picks for both'}
        </button>
        <p className="text-xs text-silver">
          These words are used for this search only and never saved, even if you keep a Mood AI history.
        </p>
      </form>

      {!r && !find.isPending && (
        <div className="flex flex-col items-center gap-2">
          {EXAMPLES.map(([x, y]) => (
            <button key={x} aria-label={`Try: ${x} And: ${y}`} onClick={() => { const na = { ...a, text: x }, nb = { ...b, text: y }; setA(na); setB(nb); submit(na, nb) }}
              className="rounded-full border border-white/10 px-3 py-1.5 text-sm text-silver transition hover:text-ivory">
              <span className={SIDE.first.text}>“{x}”</span> + <span className={SIDE.second.text}>“{y}”</span>
            </button>
          ))}
        </div>
      )}

      {r && !r.clarification && !find.isPending && (
        <div className="grid gap-3 text-left sm:grid-cols-2">
          {([['first', r.first, a], ['second', r.second, b]] as const).map(([w, m, p]) => m && (
            <div key={w} className="space-y-2">
              <p className="flex items-center gap-2 text-sm text-silver">
                <span aria-hidden className={`size-2 rounded-full ${SIDE[w].dot}`} />
                {nameOf(p, w === 'first')}
              </p>
              <Understanding m={m} align="start" max={6} />
            </div>
          ))}
        </div>
      )}

      {r && !find.isPending && (
        <button onClick={() => { find.reset(); setA({ ...a, text: '' }); setB({ ...b, text: '' }) }}
          className="text-sm text-silver underline-offset-4 hover:text-ivory hover:underline">
          Start over
        </button>
      )}
      {find.isError && (
        <p role="alert" className="text-silver">VibeAI is offline right now. It runs on the MOODORA server, which may be
          asleep. Try again in a little while.</p>
      )}
      {find.isPending && <div className="w-full text-left"><Placeholders /></div>}
      {r && !r.clarification && !find.isPending && (
        <div className="w-full text-left">
          <Results key={find.submittedAt} signedIn={signedIn} lean={(p) => lean(p as CouplePick)}
            result={{ ...r, sessionId: null }}
            footer={r.personalised ? 'Shaped by your taste as well as both of your moods. ' : ''} />
        </div>
      )}
    </div>
  )
}
