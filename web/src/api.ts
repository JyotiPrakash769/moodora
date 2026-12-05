// Typed client for the MOODORA backend. Mirrors CatalogDtos.java.
const BASE = import.meta.env.VITE_API_BASE ?? ''

export type TitleSummary = {
  id: string
  type: string
  title: string
  originalTitle: string
  year: number | null
  country: string | null
  language: string | null
  genres: string[]
  runtimeMinutes: number | null
  episodeCount: number | null
  posterUrl: string | null
  endingTone: string | null
}

export type EmotionalProfile = {
  scores: Record<string, number>
  endingTone: string | null
  verified: boolean
  method: string
  taxonomyVersion: string
}

export type TitleDetail = {
  summary: TitleSummary
  synopsis: string | null
  aliases: string[]
  backdropUrl: string | null
  emotionalProfile: EmotionalProfile | null
  source: string | null
  sourceLicence: string | null
}

export type Page<T> = { items: T[]; page: number; size: number; total: number }
export type Genre = { slug: string; name: string }

export type MoodInterpretation = {
  current_mood: string | null
  desired_mood: string | null
  content_type: string
  genres: string[]
  countries: string[]
  languages: string[]
  intensity: string | null
  ending: string
  avoid: string[]
  clarification: string | null
  engine: 'llm' | 'rules'
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${BASE}/api/v1${path}`, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...init?.headers },
  })
  if (!res.ok) {
    const body = await res.json().catch(() => null)
    throw new Error(body?.detail ?? `Request failed (${res.status})`)
  }
  return res.json() as Promise<T>
}

export type TitleFilter = { type?: string; country?: string; language?: string; genre?: string; page?: number }

export const api = {
  titles: (f: TitleFilter = {}) => {
    const q = new URLSearchParams(Object.entries(f).filter(([, v]) => v !== undefined && v !== '') as [string, string][])
    return request<Page<TitleSummary>>(`/titles?${q}`)
  },
  search: (q: string) => request<TitleSummary[]>(`/titles/search?q=${encodeURIComponent(q)}`),
  title: (id: string) => request<TitleDetail>(`/titles/${id}`),
  genres: () => request<Genre[]>('/genres'),
  interpret: (text: string) =>
    request<MoodInterpretation>('/ai/mood/interpret', { method: 'POST', body: JSON.stringify({ text }) }),
}
