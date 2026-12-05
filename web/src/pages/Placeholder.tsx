export function Placeholder({ title, body }: { title: string; body: string }) {
  return (
    <div className="max-w-xl space-y-3">
      <h1 className="font-serif text-4xl">{title}</h1>
      <p className="text-silver">{body}</p>
    </div>
  )
}
