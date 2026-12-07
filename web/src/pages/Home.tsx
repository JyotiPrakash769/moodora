import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, type TitleFilter } from '../api'
import { Orb } from '../components/Orb'
import { RowSkeleton } from '../components/Skeleton'
import { Status } from '../components/Status'
import { TitleRow } from '../components/TitleCard'
import { useToken } from '../session'

/** Each row is its own query so the home page scales with the catalogue. */
const ROWS: { heading: string; filter: TitleFilter }[] = [
  { heading: 'Popular around the world', filter: {} },
  { heading: 'Korean dramas', filter: { type: 'drama', country: 'KR' } },
  { heading: 'Indian cinema', filter: { country: 'IN', type: 'movie' } },
  { heading: 'Anime', filter: { type: 'anime' } },
  { heading: 'Odia cinema', filter: { language: 'or' } },
  { heading: 'Malayalam cinema', filter: { language: 'ml' } },
  { heading: 'Series worth following', filter: { type: 'series' } },
  { heading: 'French cinema', filter: { country: 'FR' } },
  { heading: 'Latin American stories', filter: { country: 'MX' } },
  { heading: 'Fresh releases', filter: { sort: 'newest', yearFrom: 2022 } },
]

function Row({ heading, filter }: { heading: string; filter: TitleFilter }) {
  const q = useQuery({ queryKey: ['row', filter], queryFn: () => api.titles({ ...filter, size: 20 }) })
  if (q.isPending) return <RowSkeleton label={`Loading ${heading}`} />
  return <TitleRow heading={heading} items={q.data?.items ?? []} />
}

/** Shown when signed in with personalisation on; the heading names what it's based on. */
function ForYouRow() {
  const token = useToken()
  const q = useQuery({ queryKey: ['forYou', token], queryFn: () => api.forYou(20), enabled: !!token })
  if (!q.data?.personalised || !q.data.items.length) return null
  const because = q.data.because.slice(0, 3).join(', ')
  return <TitleRow heading={because ? `For you · ${because}` : 'For you'} items={q.data.items} />
}

/** Lesser-known titles; shaped by your taste when you're signed in. */
function HiddenGemsRow() {
  const token = useToken()
  const q = useQuery({ queryKey: ['hiddenGems', token], queryFn: () => api.hiddenGems(20) })
  if (!q.data?.items.length) return null
  return <TitleRow heading={q.data.personalised ? 'Hidden gems for you' : 'Hidden gems'} items={q.data.items.map((g) => g.title)} />
}

/** "Because you enjoyed X": what feels like the title you most recently liked, saved or rated highly. */
function FeelsLikeRow() {
  const token = useToken()
  const q = useQuery({ queryKey: ['feelsLike', token], queryFn: () => api.feelsLike(20), enabled: !!token })
  if (!q.data?.items.length) return null
  return <TitleRow heading={`Because you enjoyed ${q.data.basedOn.title}`} items={q.data.items.map((i) => i.title)} />
}

/** The newest GitHub release of the project, where the Android APK is published. */
const ANDROID_RELEASE = 'https://github.com/JyotiPrakash769/moodora/releases/latest'

export function Home() {
  const first = useQuery({ queryKey: ['row', {}], queryFn: () => api.titles({ size: 20 }) })
  return (
    <div className="space-y-14">
      <section className="relative grid items-center gap-8 overflow-hidden rounded-[2rem] border border-white/5
                          bg-graphite/60 p-8 md:grid-cols-[1fr_auto] md:p-12">
        <div className="max-w-xl space-y-5">
          <p className="text-xs font-semibold uppercase tracking-[0.3em] text-lavender">VibeAI</p>
          <h1 className="font-serif text-4xl leading-tight md:text-5xl">Every mood has a story.</h1>
          <p className="text-silver">Tell us how you feel — or how you want to feel — and we’ll find the film or
            series that fits. From Seoul to Bhubaneswar to Paris.</p>
          <div className="flex flex-wrap items-center gap-3">
            <Link to="/mood" className="inline-flex rounded-full bg-ivory px-6 py-3 font-semibold text-obsidian
                                        transition hover:scale-[1.03] active:scale-[0.98]">
              Describe your mood
            </Link>
            {/* GitHub always resolves /releases/latest to the newest release, so this never needs updating. */}
            <a href={ANDROID_RELEASE} target="_blank" rel="noopener noreferrer"
               className="inline-flex items-center gap-2 rounded-full border border-white/15 px-6 py-3 font-semibold
                          text-ivory transition hover:scale-[1.03] hover:border-lavender/60 active:scale-[0.98]">
              <svg aria-hidden="true" viewBox="0 0 24 24" className="h-5 w-5 fill-current">
                <path d="M17.6 9.48l1.84-3.18a.38.38 0 0 0-.66-.38l-1.86 3.22A11.4 11.4 0 0 0 12 8.08c-1.77 0-3.43.38-4.92 1.06L5.22 5.92a.38.38 0 0 0-.66.38L6.4 9.48A10.8 10.8 0 0 0 1 18h22a10.8 10.8 0 0 0-5.4-8.52zM7 15.25a1.25 1.25 0 1 1 0-2.5 1.25 1.25 0 0 1 0 2.5zm10 0a1.25 1.25 0 1 1 0-2.5 1.25 1.25 0 0 1 0 2.5z" />
              </svg>
              Get the Android app
              <span className="sr-only">(opens the latest release on GitHub in a new tab)</span>
            </a>
          </div>
        </div>
        <div className="hidden md:block"><Orb state="idle" size={240} /></div>
      </section>
      <Status query={first} empty="The catalogue is empty." loading={<div className="space-y-14"><RowSkeleton /><RowSkeleton /></div>} />
      {first.isSuccess && <ForYouRow />}
      {first.isSuccess && <FeelsLikeRow />}
      {first.isSuccess && ROWS.slice(0, 1).map((r) => <Row key={r.heading} {...r} />)}
      {first.isSuccess && <HiddenGemsRow />}
      {first.isSuccess && ROWS.slice(1).map((r) => <Row key={r.heading} {...r} />)}
    </div>
  )
}
