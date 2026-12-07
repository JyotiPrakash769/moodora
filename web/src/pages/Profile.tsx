import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { motion } from 'motion/react'
import { useEffect, useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { api, tokenStore, type Ending, type Facet, type Preferences } from '../api'
import { Status } from '../components/Status'
import { countryName, languageName } from '../format'
import { usePreferences, useSession, useToken } from '../session'
import { field } from './SignIn'
import { SignedOutPrompt } from './Watchlist'

export function Profile() {
  const token = useToken()
  if (!token) {
    return <SignedOutPrompt heading="Profile" next="/profile"
      body="Tell MOODORA which languages, countries and genres you love, choose what it remembers, and download or erase your data at any time." />
  }
  return <Signed token={token} />
}

function Section({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <section className="space-y-5 rounded-3xl border border-white/5 bg-graphite/60 p-6 md:p-8">
      <div className="space-y-1">
        <h2 className="text-lg font-semibold">{title}</h2>
        {hint && <p className="text-sm text-silver">{hint}</p>}
      </div>
      {children}
    </section>
  )
}

function Signed({ token }: { token: string }) {
  const { user } = useSession()
  const prefs = usePreferences()
  const facets = useQuery({ queryKey: ['facets'], queryFn: api.facets, staleTime: 10 * 60_000 })
  if (!user || !prefs.data) return <Status query={prefs} />
  return (
    <div className="max-w-3xl space-y-8">
      <header className="space-y-1">
        <h1 className="font-serif text-4xl">{user.displayName ?? user.username}</h1>
        <p className="text-silver">@{user.username} · member since {new Date(user.createdAt).toLocaleDateString()}</p>
      </header>
      <PreferencesForm initial={prefs.data} token={token} languages={facets.data?.languages ?? []}
        countries={facets.data?.countries ?? []} genres={facets.data?.genres ?? []} />
      <LearnedSection token={token} />
      <AccountSection token={token} displayName={user.displayName ?? ''} />
      <DataSection username={user.username} />
    </div>
  )
}

// ------------------------------------------------------------------ preferences

const ENDINGS: { v: Ending | null; label: string }[] = [
  { v: null, label: 'Any' }, { v: 'happy', label: 'Happy' }, { v: 'bittersweet', label: 'Bittersweet' },
  { v: 'tragic', label: 'Tragic' }, { v: 'ambiguous', label: 'Open-ended' },
]

function PreferencesForm({ initial, token, languages, countries, genres }: {
  initial: Preferences; token: string; languages: Facet[]; countries: Facet[]; genres: Facet[]
}) {
  const qc = useQueryClient()
  const [p, setP] = useState(initial)
  useEffect(() => setP(initial), [initial])
  const dirty = JSON.stringify(p) !== JSON.stringify(initial)
  const save = useMutation({
    mutationFn: () => api.savePreferences(p),
    onSuccess: (saved) => {
      qc.setQueryData(['prefs', token], saved)
      for (const k of ['forYou', 'feelsLike', 'hiddenGems', 'taste']) qc.invalidateQueries({ queryKey: [k] })
    },
  })
  const set = <K extends keyof Preferences>(k: K, v: Preferences[K]) => setP((old) => ({ ...old, [k]: v }))

  return (
    <>
      <Section title="What you love" hint="Used for your “For you” row and, later, Mood AI. Pick as many as you like.">
        <ChipPicker label="Languages" options={languages.map((l) => ({ code: l.code, name: languageName(l.code) || l.name, count: l.count }))}
          selected={p.preferredLanguages} onChange={(v) => set('preferredLanguages', v)} />
        <ChipPicker label="Countries" options={countries.map((c) => ({ code: c.code.trim(), name: countryName(c.code.trim()) || c.name, count: c.count }))}
          selected={p.favouriteCountries} onChange={(v) => set('favouriteCountries', v)} />
        <ChipPicker label="Genres" options={genres.map((g) => ({ code: g.code, name: g.name, count: g.count }))}
          selected={p.favouriteGenres} onChange={(v) => set('favouriteGenres', v)} />
        <div className="space-y-2">
          <p className="text-sm text-silver">Endings you prefer</p>
          <div className="flex flex-wrap gap-2">
            {ENDINGS.map((e) => (
              <Chip key={e.label} on={p.endingPreference === e.v} onClick={() => set('endingPreference', e.v)}>{e.label}</Chip>
            ))}
          </div>
        </div>
      </Section>

      <Section title="Personalisation & privacy" hint="MOODORA only remembers what you allow.">
        <Toggle on={p.personalisationEnabled} onChange={(v) => set('personalisationEnabled', v)}
          label="Personalise recommendations" detail="Learn from your preferences, ratings, saves and reactions to suggest titles. Off means everyone sees the same thing." />
        <Toggle on={p.saveMoodHistory} onChange={(v) => set('saveMoodHistory', v)}
          label="Keep my Mood AI history" detail="Off by default. Turning it off also deletes what was kept." />
        <Toggle on={p.reducedMotion} onChange={(v) => set('reducedMotion', v)}
          label="Reduce motion" detail="Calmer transitions on every device you sign in to." />
      </Section>

      <motion.div initial={false} animate={{ opacity: dirty || save.isPending ? 1 : 0, y: dirty ? 0 : 12 }}
        inert={!dirty && !save.isPending}
        className={`sticky bottom-24 z-10 flex justify-center ${dirty ? '' : 'pointer-events-none'}`}>
        <div className="flex items-center gap-2 rounded-full border border-white/10 bg-graphite/95 p-1.5 pl-5 shadow-2xl
                        shadow-black/70 backdrop-blur-xl">
          {save.isError ? <span role="alert" className="text-sm text-rose-300">{save.error.message}</span>
            : <span className="text-sm text-silver">Unsaved changes</span>}
          <button onClick={() => setP(initial)} className="rounded-full px-4 py-2 text-sm text-silver hover:text-ivory">Discard</button>
          <button onClick={() => save.mutate()} disabled={save.isPending}
            className="rounded-full bg-ivory px-5 py-2 text-sm font-semibold text-obsidian">
            {save.isPending ? 'Saving…' : 'Save'}
          </button>
        </div>
      </motion.div>
    </>
  )
}

function ChipPicker({ label, options, selected, onChange }: {
  label: string; options: { code: string; name: string; count: number }[]; selected: string[]; onChange: (v: string[]) => void
}) {
  const [all, setAll] = useState(false)
  const norm = (c: string) => c.toLowerCase()
  const isOn = (c: string) => selected.some((s) => norm(s) === norm(c))
  // Saved picks lead, then the biggest catalogues. Order is fixed while editing so chips never move under the pointer.
  const [pinned] = useState(() => selected.map(norm))
  const sorted = [...options].sort((a, b) =>
    Number(pinned.includes(norm(b.code))) - Number(pinned.includes(norm(a.code))) || b.count - a.count)
  const shown = all ? sorted : sorted.slice(0, Math.max(14, pinned.length))
  return (
    <div className="space-y-2">
      <p className="text-sm text-silver">{label}</p>
      <div className="flex flex-wrap gap-2">
        {shown.map((o) => (
          <Chip key={o.code} on={isOn(o.code)}
            onClick={() => onChange(isOn(o.code) ? selected.filter((s) => norm(s) !== norm(o.code)) : [...selected, o.code])}>
            {o.name}
          </Chip>
        ))}
        {options.length > shown.length && (
          <button onClick={() => setAll(true)} className="px-2 text-sm text-lavender">+{options.length - shown.length} more</button>
        )}
      </div>
    </div>
  )
}

function Chip({ on, onClick, children }: { on: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button type="button" aria-pressed={on} onClick={onClick}
      className={`rounded-full border px-3.5 py-1.5 text-sm capitalize transition active:scale-[0.96]
        ${on ? 'border-lavender/50 bg-lavender/15 text-ivory' : 'border-white/10 text-silver hover:text-ivory'}`}>
      {children}
    </button>
  )
}

function Toggle({ on, onChange, label, detail }: { on: boolean; onChange: (v: boolean) => void; label: string; detail: string }) {
  return (
    <label className="flex cursor-pointer items-start justify-between gap-6">
      <span className="space-y-0.5">
        <span className="block font-medium">{label}</span>
        <span className="block text-sm text-silver">{detail}</span>
      </span>
      <button type="button" role="switch" aria-checked={on} onClick={() => onChange(!on)}
        className={`relative mt-1 h-7 w-12 shrink-0 rounded-full transition-colors ${on ? 'bg-violet' : 'bg-white/10'}`}>
        <motion.span layout transition={{ type: 'spring', stiffness: 600, damping: 34 }}
          className={`absolute top-1 h-5 w-5 rounded-full bg-ivory ${on ? 'right-1' : 'left-1'}`} />
      </button>
    </label>
  )
}

// ------------------------------------------------------------------ learning from you

function LearnedSection({ token }: { token: string }) {
  const qc = useQueryClient()
  const taste = useQuery({ queryKey: ['taste', token], queryFn: api.taste })
  const [confirming, setConfirming] = useState(false)
  const reset = useMutation({
    mutationFn: api.resetTaste,
    onSuccess: () => {
      setConfirming(false)
      for (const k of ['taste', 'forYou', 'feelsLike', 'hiddenGems']) qc.invalidateQueries({ queryKey: [k] })
    },
  })
  const t = taste.data
  const rows: [string, string[]][] = t ? [
    ['You tend to enjoy titles that feel', t.enjoys], ['You tend to steer away from', t.avoids],
    ['Genres you return to', t.genres], ['Genres you pass on', t.fewerGenres],
    ['Languages', t.languages], ['Countries', t.countries],
  ] : []

  return (
    <Section title="What MOODORA has learned"
      hint="Your ratings, saves, watches and Mood AI reactions shape your picks. Recent ones count more. It’s an estimate from what you’ve done, not a judgement about you.">
      {!t ? <Status query={taste} /> : !t.personalisation ? (
        <p className="text-sm text-silver">Personalisation is off, so nothing you do shapes your picks.</p>
      ) : t.titles === 0 ? (
        <p className="text-sm text-silver">
          Nothing yet{t.since ? ' since you started fresh' : ''}. Rate or save titles, or tap “More like this” and “Not my
          mood” in Mood AI, and your picks will start to follow your taste.
        </p>
      ) : (
        <div className="space-y-4">
          <p className="flex flex-wrap items-center gap-x-3 gap-y-1">
            <span className="rounded-full border border-lavender/40 bg-lavender/10 px-3 py-1 text-sm text-ivory">{t.stage}</span>
            <span className="text-sm text-silver">
              from {t.titles} title{t.titles === 1 ? '' : 's'}{t.since ? ` since ${new Date(t.since).toLocaleDateString()}` : ''}
            </span>
          </p>
          <dl className="grid gap-4 sm:grid-cols-2">
            {rows.filter(([, v]) => v.length > 0).map(([label, values]) => (
              <div key={label} className="space-y-1.5">
                <dt className="text-sm text-silver">{label}</dt>
                <dd className="flex flex-wrap gap-1.5">
                  {values.map((v) => (
                    <span key={v} className="rounded-full bg-white/5 px-3 py-1 text-sm capitalize text-ivory/90">{v}</span>
                  ))}
                </dd>
              </div>
            ))}
          </dl>
        </div>
      )}
      {t?.personalisation && (t.titles > 0 || confirming) && (
        <div className="space-y-2 border-t border-white/5 pt-4">
          {!confirming ? (
            <button onClick={() => setConfirming(true)} className="text-sm font-semibold text-lavender hover:text-ivory">
              Start fresh
            </button>
          ) : (
            <div className="flex flex-wrap items-center gap-3">
              <p className="text-sm text-ivory">Your picks will stop using what you’ve done so far. Your lists, ratings and
                watch history stay.</p>
              <button onClick={() => reset.mutate()} disabled={reset.isPending}
                className="rounded-full bg-ivory px-5 py-2 text-sm font-semibold text-obsidian">
                {reset.isPending ? 'Starting fresh…' : 'Start fresh'}
              </button>
              <button onClick={() => setConfirming(false)} className="text-sm text-silver">Cancel</button>
            </div>
          )}
          {reset.isError && <p role="alert" className="text-sm text-rose-300">{reset.error.message}</p>}
        </div>
      )}
    </Section>
  )
}

// ------------------------------------------------------------------ account

function AccountSection({ token, displayName }: { token: string; displayName: string }) {
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [name, setName] = useState(displayName)
  const rename = useMutation({ mutationFn: () => api.updateMe(name), onSuccess: (me) => qc.setQueryData(['me', token], me) })
  const sessions = useQuery({ queryKey: ['sessions', token], queryFn: api.sessions })
  const signOut = useMutation({
    mutationFn: (everywhere: boolean) => api.logout(everywhere).catch(() => undefined),
    onSettled: () => { tokenStore.set(null); navigate('/') },
  })
  const [pw, setPw] = useState({ current: '', next: '' })
  const changePw = useMutation({
    mutationFn: () => api.changePassword(pw.current, pw.next),
    onSuccess: () => { setPw({ current: '', next: '' }); qc.invalidateQueries({ queryKey: ['sessions'] }) },
  })

  return (
    <Section title="Account">
      <form className="flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); rename.mutate() }}>
        <label className="block flex-1 space-y-1.5">
          <span className="text-sm text-silver">Display name</span>
          <input className={field} value={name} onChange={(e) => setName(e.target.value)} maxLength={60} />
        </label>
        {name !== displayName && <button className="rounded-full bg-white/10 px-5 py-3 text-sm font-semibold">Save</button>}
      </form>

      <div className="space-y-2">
        <p className="text-sm text-silver">Signed-in devices</p>
        <ul className="divide-y divide-white/5 text-sm">
          {sessions.data?.map((s, i) => (
            <li key={i} className="flex justify-between py-2">
              <span className="capitalize">{s.client ?? 'Unknown'} {s.current && <span className="text-lavender">· this device</span>}</span>
              <span className="text-silver">last active {new Date(s.lastUsedAt).toLocaleDateString()}</span>
            </li>
          ))}
        </ul>
        <div className="flex gap-4 pt-2">
          <button onClick={() => signOut.mutate(false)} className="rounded-full border border-white/15 px-5 py-2.5 text-sm font-semibold">
            Sign out
          </button>
          <button onClick={() => signOut.mutate(true)} className="text-sm text-silver hover:text-ivory">Sign out everywhere</button>
        </div>
      </div>

      <details className="group">
        <summary className="cursor-pointer text-sm text-lavender">Change password</summary>
        <form className="mt-4 grid gap-3 sm:grid-cols-[1fr_1fr_auto]" onSubmit={(e) => { e.preventDefault(); changePw.mutate() }}>
          <input className={field} type="password" placeholder="Current password" autoComplete="current-password" required
            value={pw.current} onChange={(e) => setPw({ ...pw, current: e.target.value })} />
          <input className={field} type="password" placeholder="New password (8+)" autoComplete="new-password" required minLength={8}
            value={pw.next} onChange={(e) => setPw({ ...pw, next: e.target.value })} />
          <button className="rounded-full bg-white/10 px-5 text-sm font-semibold">Update</button>
        </form>
        {changePw.isSuccess && <p className="mt-2 text-sm text-lavender">Password changed. Other devices were signed out.</p>}
        {changePw.isError && <p role="alert" className="mt-2 text-sm text-rose-300">{changePw.error.message}</p>}
      </details>
    </Section>
  )
}

// ------------------------------------------------------------------ data rights

function DataSection({ username }: { username: string }) {
  const navigate = useNavigate()
  const exportData = useMutation({
    mutationFn: api.exportData,
    onSuccess: (data) => {
      const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }))
      const a = Object.assign(document.createElement('a'), { href: url, download: `moodora-${username}.json` })
      a.click()
      URL.revokeObjectURL(url)
    },
  })
  const clear = useMutation({ mutationFn: api.clearMoodHistory })
  const [confirming, setConfirming] = useState(false)
  const [password, setPassword] = useState('')
  const erase = useMutation({
    mutationFn: () => api.deleteAccount(password),
    onSuccess: () => { tokenStore.set(null); navigate('/') },
  })

  return (
    <Section title="Your data" hint="Everything MOODORA keeps about you is yours to take or erase.">
      <div className="flex flex-wrap gap-3">
        <button onClick={() => exportData.mutate()} className="rounded-full border border-white/15 px-5 py-2.5 text-sm font-semibold">
          {exportData.isPending ? 'Preparing…' : 'Download my data'}
        </button>
        <button onClick={() => clear.mutate()} className="rounded-full border border-white/15 px-5 py-2.5 text-sm font-semibold">
          Clear Mood AI history
        </button>
      </div>
      {clear.isSuccess && <p className="text-sm text-silver">Cleared {clear.data.deleted} saved mood session{clear.data.deleted === 1 ? '' : 's'}.</p>}

      <div className="space-y-3 border-t border-white/5 pt-5">
        {!confirming ? (
          <button onClick={() => setConfirming(true)} className="text-sm font-semibold text-rose-300 hover:text-rose-200">
            Delete my account
          </button>
        ) : (
          <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); erase.mutate() }}>
            <p className="text-sm text-ivory">
              This permanently erases your account, lists, ratings, notes, preferences and Mood AI history on every device.
              It can't be undone. Enter your password to confirm.
            </p>
            <div className="flex flex-wrap gap-3">
              <input className={`${field} !w-64`} type="password" autoComplete="current-password" required autoFocus
                value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Password" />
              <button disabled={erase.isPending} className="rounded-full bg-rose-400/90 px-5 text-sm font-semibold text-obsidian">
                Erase everything
              </button>
              <button type="button" onClick={() => { setConfirming(false); setPassword('') }} className="text-sm text-silver">Cancel</button>
            </div>
            {erase.isError && <p role="alert" className="text-sm text-rose-300">{erase.error.message}</p>}
          </form>
        )}
      </div>
    </Section>
  )
}
