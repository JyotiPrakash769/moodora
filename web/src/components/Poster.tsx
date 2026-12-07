import { useState } from 'react'
import type { TitleSummary } from '../api'
import { posterHue } from '../format'

/**
 * Real artwork only when a provider's terms allow it; otherwise (or if it fails to load) a typographic placeholder.
 * The placeholder also sits underneath while the image loads, so cards never flash empty. Rows use the card-sized
 * rendition; detail pages ask for the full one.
 */
export function Poster({ t, className = '', size = 'thumb', eager = false }: {
  t: TitleSummary; className?: string; size?: 'thumb' | 'full'; eager?: boolean
}) {
  const [failed, setFailed] = useState(false)
  const [loaded, setLoaded] = useState(false)
  const hue = posterHue(t.id)
  const src = size === 'thumb' ? (t.posterThumbUrl ?? t.posterUrl) : t.posterUrl
  const showImage = !!src && !failed
  return (
    <div className={`relative overflow-hidden ${className}`}>
      {(!showImage || !loaded) && (
        <div
          aria-hidden
          className="absolute inset-0 flex items-end p-3"
          style={{
            background: `radial-gradient(120% 80% at 30% 10%, hsl(${hue} 60% 38% / .9), transparent 60%),
                         radial-gradient(100% 70% at 90% 100%, hsl(${hue + 30} 50% 25% / .9), transparent 70%), #15151c`,
          }}
        >
          {!showImage && <span className="font-serif text-lg leading-tight text-ivory/90 line-clamp-3">{t.title}</span>}
        </div>
      )}
      {showImage && (
        <img src={src} alt={`Poster for ${t.title}`} loading={eager ? 'eager' : 'lazy'} decoding="async"
          fetchPriority={eager ? 'high' : 'auto'}
          onLoad={() => setLoaded(true)} onError={() => setFailed(true)}
          className={`absolute inset-0 h-full w-full object-cover transition-opacity duration-500 ${loaded ? 'opacity-100' : 'opacity-0'}`} />
      )}
    </div>
  )
}
