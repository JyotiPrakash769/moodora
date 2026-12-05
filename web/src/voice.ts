import { useCallback, useEffect, useRef, useState } from 'react'

/** Voice input: records in the browser, sends 16 kHz WAV to MOODORA's own server for speech-to-text.
 *  Nothing goes to a third-party speech service, and the server never stores the audio. */
const MAX_SECONDS = 30
const RATE = 16_000

export type VoiceState = 'idle' | 'recording' | 'transcribing'

export const voiceSupported = () =>
  typeof window !== 'undefined' && !!navigator.mediaDevices?.getUserMedia && typeof AudioContext !== 'undefined'

function toWav(chunks: Float32Array[], inRate: number): Blob {
  const total = chunks.reduce((n, c) => n + c.length, 0)
  const all = new Float32Array(total)
  let o = 0
  for (const c of chunks) { all.set(c, o); o += c.length }
  // Downsample by averaging each output sample's window (a simple low-pass).
  const ratio = inRate / RATE
  const n = Math.floor(total / ratio)
  const view = new DataView(new ArrayBuffer(44 + n * 2))
  const str = (at: number, s: string) => { for (let i = 0; i < s.length; i++) view.setUint8(at + i, s.charCodeAt(i)) }
  str(0, 'RIFF'); view.setUint32(4, 36 + n * 2, true); str(8, 'WAVE'); str(12, 'fmt ')
  view.setUint32(16, 16, true); view.setUint16(20, 1, true); view.setUint16(22, 1, true)
  view.setUint32(24, RATE, true); view.setUint32(28, RATE * 2, true); view.setUint16(32, 2, true); view.setUint16(34, 16, true)
  str(36, 'data'); view.setUint32(40, n * 2, true)
  for (let i = 0; i < n; i++) {
    const a = Math.floor(i * ratio), b = Math.max(a + 1, Math.floor((i + 1) * ratio))
    let sum = 0
    for (let j = a; j < b && j < total; j++) sum += all[j]
    const v = Math.max(-1, Math.min(1, sum / (b - a)))
    view.setInt16(44 + i * 2, v < 0 ? v * 0x8000 : v * 0x7fff, true)
  }
  return new Blob([view], { type: 'audio/wav' })
}

export function useVoice(transcribe: (wav: Blob) => Promise<string>, onText: (text: string) => void) {
  const [state, setState] = useState<VoiceState>('idle')
  const [level, setLevel] = useState(0)
  const [error, setError] = useState<string | null>(null)
  const rec = useRef<{ ctx: AudioContext; stream: MediaStream; chunks: Float32Array[]; timer: number } | null>(null)

  const release = () => {
    const r = rec.current
    if (!r) return null
    rec.current = null
    clearTimeout(r.timer)
    r.stream.getTracks().forEach((t) => t.stop())
    const rate = r.ctx.sampleRate
    r.ctx.close().catch(() => undefined)
    setLevel(0)
    return { chunks: r.chunks, rate }
  }

  const stop = useCallback(async () => {
    const r = release()
    if (!r) return
    const seconds = r.chunks.reduce((n, c) => n + c.length, 0) / r.rate
    if (seconds < 0.6) { setState('idle'); setError('Hold on a little longer, then tap stop.'); return }
    setState('transcribing')
    try {
      const text = await transcribe(toWav(r.chunks, r.rate))
      setState('idle')
      onText(text)
    } catch (e) {
      setState('idle')
      setError(e instanceof Error ? e.message : 'Voice input is unavailable right now')
    }
  }, [transcribe, onText])

  const start = useCallback(async () => {
    setError(null)
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      })
      const ctx = new AudioContext()
      const src = ctx.createMediaStreamSource(stream)
      const proc = ctx.createScriptProcessor(4096, 1, 1)
      const chunks: Float32Array[] = []
      proc.onaudioprocess = (e) => {
        const data = new Float32Array(e.inputBuffer.getChannelData(0))
        chunks.push(data)
        let sum = 0
        for (let i = 0; i < data.length; i += 8) sum += data[i] * data[i]
        setLevel(Math.min(1, Math.sqrt(sum / (data.length / 8)) * 6))
      }
      src.connect(proc); proc.connect(ctx.destination)
      rec.current = { ctx, stream, chunks, timer: window.setTimeout(() => stopRef.current(), MAX_SECONDS * 1000) }
      setState('recording')
    } catch {
      setError('Microphone access was blocked. You can type instead.')
    }
  }, [])

  const stopRef = useRef(stop)
  stopRef.current = stop
  useEffect(() => () => { release() }, [])

  return { state, level, error, start, stop, maxSeconds: MAX_SECONDS }
}

/** Reads text aloud with the device's own voices; nothing leaves the device. */
export function useSpeech() {
  const supported = typeof window !== 'undefined' && 'speechSynthesis' in window
  const [speaking, setSpeaking] = useState(false)
  useEffect(() => () => { if (supported) speechSynthesis.cancel() }, [supported])
  const speak = useCallback((lines: string[]) => {
    if (!supported) return
    speechSynthesis.cancel()
    lines.forEach((line, i) => {
      const u = new SpeechSynthesisUtterance(line)
      u.rate = 0.98
      if (i === 0) u.onstart = () => setSpeaking(true)
      if (i === lines.length - 1) { u.onend = () => setSpeaking(false); u.onerror = () => setSpeaking(false) }
      speechSynthesis.speak(u)
    })
  }, [supported])
  const stop = useCallback(() => { if (supported) speechSynthesis.cancel(); setSpeaking(false) }, [supported])
  return { supported, speaking, speak, stop }
}
