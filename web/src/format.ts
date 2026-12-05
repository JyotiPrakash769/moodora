const regionNames = new Intl.DisplayNames(['en'], { type: 'region' })
const languageNames = new Intl.DisplayNames(['en'], { type: 'language' })

export const countryName = (code: string | null) => (code ? regionNames.of(code) ?? code : '')
export const languageName = (code: string | null) => (code ? languageNames.of(code) ?? code : '')

const TYPE_LABELS: Record<string, string> = {
  movie: 'Film', series: 'Series', web_series: 'Web series', drama: 'Drama', anime_series: 'Anime',
  anime_film: 'Anime film', animated_film: 'Animated film', animated_series: 'Animated series',
  documentary: 'Documentary', short: 'Short',
}
export const typeLabel = (t: string) => TYPE_LABELS[t] ?? t

export function duration(t: { runtimeMinutes: number | null; episodeCount: number | null }) {
  if (t.runtimeMinutes) return `${Math.floor(t.runtimeMinutes / 60)}h ${t.runtimeMinutes % 60}m`
  if (t.episodeCount) return `${t.episodeCount} episodes`
  return ''
}

/** Deterministic hue for artwork-less posters, kept in the cool violet range of the palette. */
export function posterHue(id: string) {
  let h = 0
  for (const c of id) h = (h * 31 + c.charCodeAt(0)) >>> 0
  return 220 + (h % 90)
}
