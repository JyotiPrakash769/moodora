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
  /** Card-sized rendition of the same artwork, where the provider offers one. */
  posterThumbUrl?: string | null
  endingTone: string | null
}

export type EmotionalProfile = {
  scores: Record<string, number>
  endingTone: string | null
  verified: boolean
  method: string
  taxonomyVersion: string
}

export type Source = { name: string; licence: string; url: string | null; attribution: string | null }
export type Credit = { name: string; role: string }

export type TitleDetail = {
  summary: TitleSummary
  synopsis: string | null
  aliases: string[]
  backdropUrl: string | null
  episodeMinutes: number | null
  people: Credit[]
  emotionalProfile: EmotionalProfile | null
  sources: Source[]
}

export type Facet = { code: string; name: string; count: number }
export type Facets = {
  types: Facet[]; countries: Facet[]; languages: Facet[]; genres: Facet[]
  minYear: number | null; maxYear: number | null
}

/** Discover: why a result matched. */
export type DiscoverMatch = 'title' | 'alias' | 'spelling' | 'words' | 'person' | 'story'
export type DiscoverHit = { title: TitleSummary; match: DiscoverMatch; why: string; score: number }
export type DiscoverPerson = { name: string; roles: string[]; titles: number; knownFor: string[] }
export type Discovery = {
  query: string
  /** The title Discover is confident was meant; not repeated in results. */
  best: DiscoverHit | null
  results: DiscoverHit[]
  people: DiscoverPerson[]
  /** The spelling Discover went with, when the query looked misspelled. */
  correction: string | null
  understood: { year: number | null; types: string[]; story: boolean }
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
  /** Longest film or episode that fits the time the person said they have. */
  max_minutes?: number | null
  hidden_gems?: boolean
  clarification: string | null
  engine: 'llm' | 'rules'
}

// ------------------------------------------------------------------ VibeAI (mirror vibeai/)

export type Signal = 'like' | 'dislike' | 'not_my_mood' | 'saved' | 'watched' | 'skip'
export type Recommendation = {
  title: TitleSummary
  /** Spoiler-free. "ai" = written by the local model and checked; "template" = built from the profile. */
  explanation: string
  explanationSource: 'ai' | 'template'
  /** Strongest emotional traits. An interpretation unless feelVerified. */
  feel: string[]
  feelVerified: boolean
  saved: boolean
  /** A title the person enjoyed that feels much like this one. */
  because: string | null
}
export type RecommendResult = {
  sessionId: string | null
  interpretation: MoodInterpretation
  items: Recommendation[]
  personalised: boolean
  semantic: boolean
  note: string | null
  want: string | null
}
/** Couple Mode: who a pick suits. "first"/"second" mean it leans towards that person's request. */
export type Suits = 'both' | 'first' | 'second'
export type CouplePick = Recommendation & { suits: Suits; fitFirst: number; fitSecond: number }
export type CoupleResult = {
  first: MoodInterpretation
  second: MoodInterpretation | null
  items: CouplePick[]
  personalised: boolean
  semantic: boolean
  note: string | null
  want: string | null
  /** One request was too vague; the question is for that person. */
  clarification: string | null
  clarificationFor: 'first' | 'second' | null
}
export type Partner = { name: string; text: string }
/** What MOODORA has learned from the person's reactions, in words. */
export type Taste = {
  personalisation: boolean
  stage: string
  titles: number
  enjoys: string[]
  avoids: string[]
  genres: string[]
  fewerGenres: string[]
  languages: string[]
  countries: string[]
  since: string | null
}
export type SimilarItem = { title: TitleSummary; sharedFeel: string[] }
export type Gem = { title: TitleSummary; feel: string[]; feelVerified: boolean; because: string | null }
export type MoodHistoryEntry = { id: string; text: string; createdAt: string; results: number }

// ------------------------------------------------------------------ accounts & library (mirror account/, library/)

export type Me = { id: string; username: string; displayName: string | null; createdAt: string }
export type AuthResponse = { token: string; expiresAt: string; user: Me }
export type Ending = 'happy' | 'bittersweet' | 'tragic' | 'ambiguous'
export type Preferences = {
  personalisationEnabled: boolean
  saveMoodHistory: boolean
  preferredLanguages: string[]
  favouriteCountries: string[]
  favouriteGenres: string[]
  endingPreference: Ending | null
  region: string | null
  reducedMotion: boolean
}
export type Session = { client: string | null; createdAt: string; lastUsedAt: string; current: boolean }
export type ForYou = { personalised: boolean; because: string[]; items: TitleSummary[] }
export type ListInfo = { id: string; name: string; isDefault: boolean; count: number }
export type ListItem = { title: TitleSummary; addedAt: string; watched: boolean; rating: number | null; note: string | null }
export type ListView = { list: ListInfo; lists: ListInfo[]; items: ListItem[] }
/** rating is 1–10; shown as five stars with halves. */
export type TitleState = {
  inWatchlist: boolean; lists: string[]; watched: boolean; watchedAt: string | null; rating: number | null; note: string | null
}
export type WatchedItem = { title: TitleSummary; watchedAt: string; rating: number | null }

// The bearer token lives in localStorage: there are no cookies, so no CSRF surface; React escapes output.
const TOKEN_KEY = 'moodora.token'
export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t: string | null) => {
    if (t) localStorage.setItem(TOKEN_KEY, t)
    else localStorage.removeItem(TOKEN_KEY)
    window.dispatchEvent(new Event('moodora:auth'))
  },
}

export class ApiError extends Error {
  readonly status: number
  constructor(message: string, status: number) {
    super(message)
    this.status = status
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const token = tokenStore.get()
  const res = await fetch(`${BASE}/api/v1${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...init?.headers,
    },
  })
  if (res.status === 401 && token && !path.startsWith('/auth/')) tokenStore.set(null) // expired or revoked elsewhere
  if (!res.ok) {
    const body = await res.json().catch(() => null)
    throw new ApiError(body?.detail ?? `Request failed (${res.status})`, res.status)
  }
  if (res.status === 204) return undefined as T
  return res.json() as Promise<T>
}

const json = (method: string, body?: unknown): RequestInit => ({ method, body: body === undefined ? undefined : JSON.stringify(body) })

export type TitleFilter = {
  type?: string; country?: string; language?: string; genre?: string
  yearFrom?: number; yearTo?: number; sort?: 'popular' | 'newest' | 'oldest'; page?: number; size?: number
}

export const api = {
  titles: (f: TitleFilter = {}) => {
    const q = new URLSearchParams(
      Object.entries(f).filter(([, v]) => v !== undefined && v !== '').map(([k, v]) => [k, String(v)]),
    )
    return request<Page<TitleSummary>>(`/titles?${q}`)
  },
  search: (q: string) => request<TitleSummary[]>(`/titles/search?q=${encodeURIComponent(q)}`),
  discover: (q: string, signal?: AbortSignal) =>
    request<Discovery>(`/discover?q=${encodeURIComponent(q)}`, { signal }),
  suggest: (q: string, signal?: AbortSignal) =>
    request<DiscoverHit[]>(`/discover/suggest?q=${encodeURIComponent(q)}`, { signal }),
  title: (id: string) => request<TitleDetail>(`/titles/${id}`),
  genres: () => request<Genre[]>('/genres'),
  facets: () => request<Facets>('/facets'),
  interpret: (text: string) =>
    request<MoodInterpretation>('/ai/mood/interpret', { method: 'POST', body: JSON.stringify({ text }) }),
  recommend: (text: string, size = 12) => request<RecommendResult>('/ai/recommend', json('POST', { text, size })),
  couple: (first: Partner, second: Partner, size = 12) =>
    request<CoupleResult>('/ai/couple', json('POST', { first, second, size })),
  transcribe: (wav: Blob) =>
    request<{ text: string }>('/ai/transcribe', { method: 'POST', body: wav, headers: { 'Content-Type': 'audio/wav' } })
      .then((r) => r.text),
  explain: (want: string, titleIds: string[]) =>
    request<{ explanations: Record<string, string> }>('/ai/explain', json('POST', { want, titleIds })),
  feedback: (titleId: string, signal: Signal, sessionId: string | null, undo = false) =>
    request<void>('/ai/feedback', json('POST', { titleId, signal, sessionId, undo })),
  hiddenGems: (size = 20) => request<{ personalised: boolean; items: Gem[] }>(`/ai/hidden-gems?size=${size}`),
  /** null when there's nothing recent to go on (204). */
  feelsLike: (size = 20) =>
    request<{ basedOn: TitleSummary; items: SimilarItem[] } | undefined>(`/ai/feels-like?size=${size}`).then((r) => r ?? null),
  similar: (id: string, size = 12) => request<{ items: SimilarItem[] }>(`/ai/similar/${id}?size=${size}`),
  moodHistory: () => request<MoodHistoryEntry[]>('/ai/history'),
  forgetMood: (id: string) => request<void>(`/ai/history/${id}`, json('DELETE')),

  register: (username: string, password: string, displayName?: string) =>
    request<AuthResponse>('/auth/register', json('POST', { username, password, displayName, client: 'web' })),
  login: (username: string, password: string) =>
    request<AuthResponse>('/auth/login', json('POST', { username, password, client: 'web' })),
  logout: (everywhere = false) => request<void>(`/auth/logout?everywhere=${everywhere}`, json('POST')),

  me: () => request<Me>('/users/me'),
  updateMe: (displayName: string) => request<Me>('/users/me', json('PATCH', { displayName })),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('/users/me/password', json('POST', { currentPassword, newPassword })),
  deleteAccount: (password: string) => request<void>('/users/me', json('DELETE', { password })),
  exportData: () => request<unknown>('/users/me/export'),
  preferences: () => request<Preferences>('/users/me/preferences'),
  savePreferences: (p: Preferences) => request<Preferences>('/users/me/preferences', json('PUT', p)),
  sessions: () => request<Session[]>('/users/me/sessions'),
  clearMoodHistory: () => request<{ deleted: number }>('/users/me/recommendation-history', json('DELETE')),
  taste: () => request<Taste>('/users/me/taste'),
  resetTaste: () => request<void>('/users/me/taste', json('DELETE')),
  forYou: (size = 20) => request<ForYou>(`/users/me/for-you?size=${size}`),

  watchlist: (list?: string) => request<ListView>(`/watchlist${list ? `?list=${list}` : ''}`),
  save: (titleId: string, listId?: string) => request<TitleState>('/watchlist', json('POST', { titleId, listId })),
  unsave: (titleId: string, listId?: string) =>
    request<TitleState>(`/watchlist/${titleId}${listId ? `?list=${listId}` : ''}`, json('DELETE')),
  lists: () => request<ListInfo[]>('/watchlist/lists'),
  createList: (name: string) => request<ListInfo>('/watchlist/lists', json('POST', { name })),
  renameList: (id: string, name: string) => request<ListInfo>(`/watchlist/lists/${id}`, json('PATCH', { name })),
  deleteList: (id: string) => request<void>(`/watchlist/lists/${id}`, json('DELETE')),

  titleState: (id: string) => request<TitleState>(`/library/titles/${id}`),
  setWatched: (id: string, watched: boolean) =>
    request<TitleState>(`/library/titles/${id}/watched`, json(watched ? 'PUT' : 'DELETE')),
  rate: (id: string, rating: number | null) => rating === null
    ? request<TitleState>(`/library/titles/${id}/rating`, json('DELETE'))
    : request<TitleState>(`/library/titles/${id}/rating`, json('PUT', { rating })),
  setNote: (id: string, note: string) => note.trim()
    ? request<TitleState>(`/library/titles/${id}/note`, json('PUT', { note }))
    : request<TitleState>(`/library/titles/${id}/note`, json('DELETE')),
  watched: (page = 1) => request<Page<WatchedItem>>(`/library/watched?page=${page}&size=60`),
}
