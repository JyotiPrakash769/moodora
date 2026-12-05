import { motion, useReducedMotion, type TargetAndTransition } from 'motion/react'

export type OrbState = 'idle' | 'listening' | 'processing' | 'responding'

/** The VibeAI orb. Each state has its own motion signature (spec §4.5). */
export function Orb({ state, size = 220 }: { state: OrbState; size?: number }) {
  const reduce = useReducedMotion()
  const core: Record<OrbState, TargetAndTransition> = {
    idle: { scale: [1, 1.05, 1], transition: { duration: 4, repeat: Infinity, ease: 'easeInOut' } },
    listening: { scale: [1, 1.1, 1], transition: { duration: 1.2, repeat: Infinity, ease: 'easeInOut' } },
    processing: { rotate: 360, scale: 0.94, transition: { duration: 3, repeat: Infinity, ease: 'linear' } },
    responding: { scale: [1, 1.03, 0.98, 1.02, 1], transition: { duration: 1.6, repeat: Infinity } },
  }

  return (
    <div className="relative grid place-items-center" style={{ width: size, height: size }} role="img"
         aria-label={`VibeAI is ${state}`}>
      {state === 'listening' && !reduce &&
        [0, 1, 2].map((i) => (
          <motion.span key={i} className="absolute inset-0 rounded-full border border-lavender/40"
            initial={{ scale: 0.6, opacity: 0.8 }} animate={{ scale: 1.5, opacity: 0 }}
            transition={{ duration: 2.4, repeat: Infinity, delay: i * 0.8, ease: 'easeOut' }} />
        ))}
      <div className="absolute inset-[-20%] rounded-full bg-violet/25 blur-3xl" />
      <motion.div
        className="relative h-[70%] w-[70%] rounded-full"
        style={{
          background: 'conic-gradient(from 0deg, #a78bfa, #7662c9, #f2f0ed55, #a78bfa)',
          filter: 'blur(1px)',
          boxShadow: '0 0 80px #a78bfa55, inset 0 0 40px #09090d88',
        }}
        animate={reduce ? undefined : core[state]}
      >
        <div className="absolute inset-[12%] rounded-full"
             style={{ background: 'radial-gradient(circle at 38% 32%, #f2f0edcc, #a78bfa66 35%, #09090d 80%)' }} />
      </motion.div>
    </div>
  )
}
