import { Link, isRouteErrorResponse, useRouteError } from 'react-router'
import { Orb } from './Orb'

/** Shown instead of a blank screen if a page fails to render. */
export function RouteError() {
  const error = useRouteError()
  const missing = isRouteErrorResponse(error) && error.status === 404
  return (
    <main role="alert" className="mx-auto flex min-h-dvh max-w-md flex-col items-center justify-center gap-6 px-6 text-center">
      <Orb state="idle" size={140} />
      <h1 className="font-serif text-3xl">{missing ? 'Lost the plot' : 'Something went wrong'}</h1>
      <p className="text-silver">
        {missing ? 'This page doesn’t exist.' : 'This page hit a snag. Reloading usually fixes it; your saved titles are safe.'}
      </p>
      <div className="flex gap-3">
        {!missing && (
          <button onClick={() => window.location.reload()}
            className="rounded-full bg-ivory px-5 py-2.5 font-semibold text-obsidian">Reload</button>
        )}
        <Link to="/" className="rounded-full border border-white/15 px-5 py-2.5 font-semibold">Go home</Link>
      </div>
    </main>
  )
}
