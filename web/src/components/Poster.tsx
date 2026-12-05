import { useState } from 'react'
import type { TitleSummary } from '../api'
import { posterHue } from '../format'

/** Real artwork only when a provider's terms allow it; otherwise (or if it fails to load) a typographic placeholder. */
export function Poster({ t, className = '' }: { t: TitleSummary; className?: string }) {
  const [failed, setFailed] = useState(false)
  const hue = posterHue(t.id)
  if (t.posterUrl && !failed) {
    return (
      <img src={t.posterUrl} alt={`Poster for ${t.title}`} loading="lazy" decoding="async"
        onError={() => setFailed(true)} className={`bg-graphite object-cover ${className}`} />
    )
  }
  return (
    <div
      aria-hidden
      className={`relative flex items-end overflow-hidden p-3 ${className}`}
      style={{
        background: `radial-gradient(120% 80% at 30% 10%, hsl(${hue} 60% 38% / .9), transparent 60%),
                     radial-gradient(100% 70% at 90% 100%, hsl(${hue + 30} 50% 25% / .9), transparent 70%), #15151c`,
      }}
    >
      <span className="font-serif text-lg leading-tight text-ivory/90 line-clamp-3">{t.title}</span>
    </div>
  )
}
