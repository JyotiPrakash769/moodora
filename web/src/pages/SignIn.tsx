import { useMutation } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'motion/react'
import { useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { api, tokenStore } from '../api'

export const field = `w-full rounded-2xl border border-white/10 bg-graphite px-4 py-3 text-ivory
  placeholder:text-silver/60 focus:border-lavender/60 focus:outline-none`

export function SignIn() {
  const [params] = useSearchParams()
  const next = params.get('next')?.startsWith('/') ? params.get('next')! : '/'
  const [mode, setMode] = useState<'in' | 'up'>(params.get('mode') === 'up' ? 'up' : 'in')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [displayName, setDisplayName] = useState('')
  const navigate = useNavigate()

  const submit = useMutation({
    mutationFn: () => mode === 'in'
      ? api.login(username.trim(), password)
      : api.register(username.trim(), password, displayName.trim() || undefined),
    onSuccess: (res) => {
      tokenStore.set(res.token)
      navigate(next, { replace: true })
    },
  })

  return (
    <div className="mx-auto max-w-md space-y-8 pt-6">
      <div className="space-y-2">
        <h1 className="font-serif text-4xl">{mode === 'in' ? 'Welcome back' : 'Create your account'}</h1>
        <p className="text-silver">
          {mode === 'in'
            ? 'Your watchlist, ratings and preferences, on every device.'
            : 'A username and a password are all we need. No email, no real name.'}
        </p>
      </div>

      <div role="tablist" className="flex w-fit gap-1 rounded-full border border-white/10 bg-graphite/70 p-1">
        {(['in', 'up'] as const).map((m) => (
          <button key={m} role="tab" aria-selected={mode === m} onClick={() => { setMode(m); submit.reset() }}
            className={`relative rounded-full px-4 py-2 text-sm font-medium ${mode === m ? 'text-ivory' : 'text-silver'}`}>
            {mode === m && <motion.span layoutId="auth-tab" className="absolute inset-0 rounded-full bg-white/10" />}
            <span className="relative">{m === 'in' ? 'Sign in' : 'Create account'}</span>
          </button>
        ))}
      </div>

      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); submit.mutate() }}>
        <label className="block space-y-1.5">
          <span className="text-sm text-silver">Username</span>
          <input className={field} value={username} onChange={(e) => setUsername(e.target.value)} required
            autoComplete="username" autoCapitalize="none" spellCheck={false} minLength={3} maxLength={30}
            pattern="[A-Za-z0-9_.\-]{3,30}" title="3–30 letters, digits, dots, dashes or underscores" />
        </label>
        <AnimatePresence initial={false}>
          {mode === 'up' && (
            <motion.label initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: 'auto' }}
              exit={{ opacity: 0, height: 0 }} className="block space-y-1.5 overflow-hidden">
              <span className="text-sm text-silver">Display name <span className="text-silver/60">(optional)</span></span>
              <input className={field} value={displayName} onChange={(e) => setDisplayName(e.target.value)} maxLength={60} />
            </motion.label>
          )}
        </AnimatePresence>
        <label className="block space-y-1.5">
          <span className="text-sm text-silver">Password</span>
          <input className={field} type="password" value={password} onChange={(e) => setPassword(e.target.value)} required
            autoComplete={mode === 'in' ? 'current-password' : 'new-password'} minLength={mode === 'up' ? 8 : 1} maxLength={128} />
          {mode === 'up' && <span className="text-xs text-silver/70">At least 8 characters. A short phrase works well.</span>}
        </label>

        {submit.isError && <p role="alert" className="text-sm text-rose-300">{submit.error.message}</p>}

        <button type="submit" disabled={submit.isPending}
          className="w-full rounded-full bg-ivory px-6 py-3 font-semibold text-obsidian transition
                     hover:scale-[1.01] active:scale-[0.99] disabled:opacity-60">
          {submit.isPending ? 'One moment…' : mode === 'in' ? 'Sign in' : 'Create account'}
        </button>
      </form>
    </div>
  )
}
