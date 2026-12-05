import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api } from '../api'
import { TitleRow } from '../components/TitleCard'
import { Orb } from '../components/Orb'
import { Status } from '../components/Status'

export function Home() {
  const all = useQuery({ queryKey: ['titles', 'home'], queryFn: () => api.titles() })
  const items = all.data?.items ?? []

  return (
    <div className="space-y-14">
      <section className="relative grid items-center gap-8 overflow-hidden rounded-[2rem] border border-white/5
                          bg-graphite/60 p-8 md:grid-cols-[1fr_auto] md:p-12">
        <div className="max-w-xl space-y-5">
          <p className="text-xs font-semibold uppercase tracking-[0.3em] text-lavender">VibeAI</p>
          <h1 className="font-serif text-4xl leading-tight md:text-5xl">Every mood has a story.</h1>
          <p className="text-silver">Tell us how you feel — or how you want to feel — and we’ll find the film or
            series that fits. From Seoul to Bhubaneswar to Paris.</p>
          <Link to="/mood" className="inline-flex rounded-full bg-ivory px-6 py-3 font-semibold text-obsidian
                                      transition hover:scale-[1.03] active:scale-[0.98]">
            Describe your mood
          </Link>
        </div>
        <div className="hidden md:block"><Orb state="idle" size={240} /></div>
      </section>

      <Status query={all} empty="The catalogue is empty." />
      <TitleRow heading="Popular around the world" items={items} />
      <TitleRow heading="Comfort watches" items={items.filter((t) => t.endingTone === 'happy')} />
      <TitleRow heading="Korean stories" items={items.filter((t) => t.country === 'KR')} />
      <TitleRow heading="From India" items={items.filter((t) => t.country === 'IN')} />
      <TitleRow heading="Anime & animation" items={items.filter((t) => t.genres.includes('animation'))} />
    </div>
  )
}
