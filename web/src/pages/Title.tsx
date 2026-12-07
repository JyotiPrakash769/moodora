import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { motion } from 'motion/react'
import { Link, useParams } from 'react-router'
import { api } from '../api'
import { LibraryActions } from '../components/LibraryActions'
import { Poster } from '../components/Poster'
import { DetailSkeleton } from '../components/Skeleton'
import { Status } from '../components/Status'
import { TitleRow } from '../components/TitleCard'
import { countryName, duration, languageName, typeLabel } from '../format'

const SHOWN = ['comfort', 'romance', 'hopefulness', 'humour', 'sadness', 'suspense', 'intensity', 'inspiration']

export function Title() {
  const { id = '' } = useParams()
  const q = useQuery({ queryKey: ['title', id], queryFn: () => api.title(id) })
  if (!q.data) return <Status query={q} loading={<DetailSkeleton />} />
  const { summary: t, synopsis, aliases, emotionalProfile: ep, people, sources, episodeMinutes } = q.data
  const directors = people.filter((p) => p.role === 'director' || p.role === 'creator')
  const cast = people.filter((p) => p.role === 'cast')

  return (
    <article className="grid gap-10 md:grid-cols-[280px_1fr]">
      <div className="mx-auto w-full max-w-[260px] self-start overflow-hidden rounded-3xl ring-1 ring-white/5 md:max-w-none">
        <Poster t={t} size="full" eager className="aspect-[2/3] w-full" />
      </div>
      <div className="min-w-0 space-y-8">
        <header className="space-y-3">
          <p className="text-sm text-silver">
            {[typeLabel(t.type), t.year, countryName(t.country), languageName(t.language), duration(t),
              episodeMinutes ? `${episodeMinutes} min episodes` : null]
              .filter(Boolean).join(' · ')}
          </p>
          <h1 className="font-serif text-4xl md:text-5xl">{t.title}</h1>
          {t.originalTitle !== t.title && <p className="text-lg text-silver">{t.originalTitle}</p>}
          {aliases.length > 0 && <p className="text-xs text-silver">Also known as {aliases.join(', ')}</p>}
          <div className="flex flex-wrap gap-2 pt-1">
            {t.genres.map((g) => (
              <Link key={g} to={`/explore?genre=${g}`}
                className="rounded-full border border-white/10 px-3 py-1 text-xs capitalize text-silver hover:text-ivory">
                {g.replace('-', ' ')}
              </Link>
            ))}
          </div>
        </header>

        <LibraryActions titleId={t.id} />

        {synopsis && <p className="max-w-2xl text-lg leading-relaxed text-ivory/90">{synopsis}</p>}

        {people.length > 0 && (
          <dl className="grid max-w-2xl gap-3 text-sm sm:grid-cols-[110px_1fr]">
            {directors.length > 0 && (<><dt className="text-silver">Director</dt><dd>{directors.map((p) => p.name).join(', ')}</dd></>)}
            {cast.length > 0 && (<><dt className="text-silver">Cast</dt><dd>{cast.map((p) => p.name).join(', ')}</dd></>)}
          </dl>
        )}

        {ep && (
          <section className="max-w-2xl space-y-4 rounded-3xl border border-white/5 bg-graphite/60 p-6">
            <div className="flex items-baseline justify-between">
              <h2 className="font-semibold">Emotional profile</h2>
              <span className="text-xs text-silver">
                {ep.verified ? 'Verified' : 'Interpretation · not verified'}
              </span>
            </div>
            <ul className="space-y-3">
              {SHOWN.filter((k) => k in ep.scores).map((k, i) => (
                <li key={k} className="grid grid-cols-[110px_1fr_24px] items-center gap-3 text-sm">
                  <span className="capitalize text-silver">{k}</span>
                  <div className="h-1.5 overflow-hidden rounded-full bg-white/5">
                    <motion.div className="h-full rounded-full bg-gradient-to-r from-violet to-lavender"
                      initial={{ width: 0 }} animate={{ width: `${ep.scores[k] * 10}%` }}
                      transition={{ delay: 0.1 + i * 0.05, duration: 0.6, ease: [0.22, 1, 0.36, 1] }} />
                  </div>
                  <span className="text-right tabular-nums text-silver">{ep.scores[k]}</span>
                </li>
              ))}
            </ul>
            {ep.endingTone && <EndingTone tone={ep.endingTone} />}
          </section>
        )}

        <section className="max-w-2xl space-y-2">
          <h2 className="font-semibold">Where to watch</h2>
          <p className="text-sm text-silver">
            No verified availability yet for your region. MOODORA only lists authorised services it can confirm.
          </p>
        </section>

        {sources.length > 0 && (
          <p className="max-w-2xl text-xs leading-relaxed text-silver">
            Data from{' '}
            {sources.map((s, i) => (
              <span key={s.name}>
                {i > 0 && ', '}
                {s.url ? <a href={s.url} target="_blank" rel="noreferrer" className="underline decoration-white/20 hover:text-ivory">{s.name}</a> : s.name}
                {' '}({s.licence})
              </span>
            ))}
            {t.posterUrl && sources.some((s) => s.name === 'TVmaze') && ' · Poster via TVmaze'}
          </p>
        )}

        <SimilarFeeling id={t.id} />
      </div>
    </article>
  )
}

/** How a story ends is itself a spoiler, so it stays hidden until asked for. */
function EndingTone({ tone }: { tone: string }) {
  const [shown, setShown] = useState(false)
  return shown
    ? <p className="text-sm text-silver">Ending tone: <span className="text-ivory">{tone}</span></p>
    : <button onClick={() => setShown(true)} className="text-sm text-silver underline-offset-4 hover:text-ivory hover:underline">
        Show ending tone (mild spoiler)
      </button>
}

function SimilarFeeling({ id }: { id: string }) {
  const q = useQuery({ queryKey: ['similar', id], queryFn: () => api.similar(id, 16) })
  const items = q.data?.items ?? []
  // Name the feeling most of them share with this title, when there is one.
  const counts = new Map<string, number>()
  items.forEach((s) => s.sharedFeel.forEach((f) => counts.set(f, (counts.get(f) ?? 0) + 1)))
  const top = [...counts.entries()].sort((a, b) => b[1] - a[1])[0]
  const heading = top && top[1] >= items.length / 2 ? `Similar feeling · ${top[0]}` : 'Similar feeling'
  return <TitleRow heading={heading} items={items.map((s) => s.title)} />
}
