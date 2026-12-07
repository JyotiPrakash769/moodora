import { motion } from 'motion/react'
import { Link } from 'react-router'
import type { TitleSummary } from '../api'
import { countryName, typeLabel } from '../format'
import { Poster } from './Poster'

export function TitleCard({ t, index = 0 }: { t: TitleSummary; index?: number }) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 16 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: Math.min(index, 10) * 0.04, duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
    >
      <Link to={`/title/${t.id}`} className="group block">
        <div className="overflow-hidden rounded-2xl ring-1 ring-white/5 transition duration-300 group-hover:ring-lavender/40">
          <Poster t={t} className="aspect-[2/3] w-full transition duration-500 group-hover:scale-[1.04]" />
        </div>
        <div className="mt-3 space-y-0.5 px-0.5">
          <p className="truncate font-semibold text-ivory">{t.title}</p>
          <p className="truncate text-sm text-silver">
            {[t.year, typeLabel(t.type), countryName(t.country)].filter(Boolean).join(' · ')}
          </p>
        </div>
      </Link>
    </motion.div>
  )
}

export function TitleRow({ heading, items }: { heading: string; items: TitleSummary[] }) {
  if (!items.length) return null
  return (
    <section className="space-y-4" aria-label={heading}>
      <h2 className="text-lg font-semibold tracking-tight">{heading}</h2>
      <div className="no-scrollbar -mx-4 flex snap-x scroll-px-4 gap-4 overflow-x-auto px-4 pb-2 sm:-mx-6 sm:scroll-px-6 sm:px-6">
        {items.map((t, i) => (
          <div key={t.id} className="w-36 shrink-0 snap-start sm:w-44">
            <TitleCard t={t} index={i} />
          </div>
        ))}
      </div>
    </section>
  )
}

export function TitleGrid({ items }: { items: TitleSummary[] }) {
  return (
    <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
      {items.map((t, i) => <TitleCard key={t.id} t={t} index={i} />)}
    </div>
  )
}
