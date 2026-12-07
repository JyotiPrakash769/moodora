/** Placeholders shaped like what's coming, so the page doesn't jump when it arrives. Shimmer stops under reduced motion. */
const block = 'skeleton rounded-2xl bg-graphite/70'

export function RowSkeleton({ label = 'Loading titles' }: { label?: string }) {
  return (
    <section className="space-y-4" aria-busy="true" aria-label={label}>
      <div className={`${block} h-5 w-48 rounded-full`} />
      <div className="-mx-4 flex gap-4 overflow-hidden px-4 sm:-mx-6 sm:px-6">
        {Array.from({ length: 8 }, (_, i) => (
          <div key={i} className="w-36 shrink-0 space-y-3 sm:w-44">
            <div className={`${block} aspect-[2/3]`} />
            <div className={`${block} h-4 w-3/4 rounded-full`} />
            <div className={`${block} h-3 w-1/2 rounded-full`} />
          </div>
        ))}
      </div>
    </section>
  )
}

export function GridSkeleton({ count = 12 }: { count?: number }) {
  return (
    <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6" aria-busy="true" aria-label="Loading titles">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="space-y-3">
          <div className={`${block} aspect-[2/3]`} />
          <div className={`${block} h-4 w-3/4 rounded-full`} />
        </div>
      ))}
    </div>
  )
}

export function DetailSkeleton() {
  return (
    <div className="grid gap-10 md:grid-cols-[280px_1fr]" aria-busy="true" aria-label="Loading title">
      <div className={`${block} mx-auto aspect-[2/3] w-full max-w-[260px] rounded-3xl md:max-w-none`} />
      <div className="space-y-5">
        <div className={`${block} h-4 w-64 rounded-full`} />
        <div className={`${block} h-12 w-3/4`} />
        <div className="flex gap-2">{[0, 1, 2].map((i) => <div key={i} className={`${block} h-7 w-20 rounded-full`} />)}</div>
        <div className={`${block} h-11 w-80 rounded-full`} />
        <div className="max-w-2xl space-y-2">{[0, 1, 2].map((i) => <div key={i} className={`${block} h-4 rounded-full`} />)}</div>
      </div>
    </div>
  )
}

export function BlockSkeleton({ className = 'h-48' }: { className?: string }) {
  return <div className={`${block} ${className} rounded-3xl`} aria-busy="true" aria-label="Loading" />
}
