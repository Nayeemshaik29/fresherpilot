import { useCallback, useEffect, useRef, useState } from 'react'
import { DEMO } from './demo'

/** The parts of the Web Speech API we use. TypeScript's DOM types don't include recognition. */
interface Recognition {
  lang: string
  interimResults: boolean
  continuous: boolean
  onresult: ((e: { resultIndex: number; results: ArrayLike<ArrayLike<{ transcript: string }> & { isFinal: boolean }> }) => void) | null
  onerror: ((e: { error: string }) => void) | null
  onend: (() => void) | null
  start(): void
  abort(): void
}
type RecognitionCtor = new () => Recognition

const ctor = () => {
  // Android app web views list the API but refuse to listen.
  if (DEMO) return undefined
  const w = window as unknown as { SpeechRecognition?: RecognitionCtor; webkitSpeechRecognition?: RecognitionCtor }
  return w.SpeechRecognition ?? w.webkitSpeechRecognition
}

export type SpeechProblem = 'blocked' | 'failed'

/**
 * Dictation: finished phrases go to onPhrase, the phrase being spoken is `interim`. The browser (or its maker's speech
 * service) turns the voice into text; no audio ever reaches our server.
 */
export function useDictation(onPhrase: (text: string) => void) {
  const supported = Boolean(ctor())
  const [listening, setListening] = useState(false)
  const [interim, setInterim] = useState('')
  const [problem, setProblem] = useState<SpeechProblem | null>(null)
  const current = useRef<Recognition | null>(null)
  const phrase = useRef(onPhrase)
  useEffect(() => {
    phrase.current = onPhrase
  }, [onPhrase])

  const stop = useCallback(() => {
    const r = current.current
    current.current = null
    r?.abort()
    setListening(false)
    setInterim('')
  }, [])

  const start = useCallback(() => {
    const Ctor = ctor()
    if (!Ctor || current.current) return
    setProblem(null)
    const r = new Ctor()
    r.lang = 'en-IN'
    r.interimResults = true
    // One phrase at a time, restarted in onend: "continuous" repeats earlier words on Android.
    r.continuous = false
    r.onresult = (e) => {
      if (current.current !== r) return
      let live = ''
      for (let i = e.resultIndex; i < e.results.length; i++) {
        const text = e.results[i][0].transcript.trim()
        if (e.results[i].isFinal) {
          if (text) phrase.current(text)
        } else live += ` ${text}`
      }
      setInterim(live.trim())
    }
    r.onerror = (e) => {
      // Silence is normal while thinking; onend starts listening again.
      if (e.error === 'no-speech' || e.error === 'aborted') return
      setProblem(e.error === 'not-allowed' || e.error === 'service-not-allowed' ? 'blocked' : 'failed')
      stop()
    }
    r.onend = () => {
      if (current.current !== r) return
      setInterim('')
      try {
        r.start()
      } catch {
        stop()
      }
    }
    current.current = r
    try {
      r.start()
      setListening(true)
    } catch {
      current.current = null
      setProblem('failed')
    }
  }, [stop])

  useEffect(() => stop, [stop])
  return { supported, listening, interim, problem, start, stop }
}

/** Reads text aloud with the phone's own voice. Returns false when the browser can't. */
export function readAloud(text: string): boolean {
  if (!('speechSynthesis' in window)) return false
  window.speechSynthesis.cancel()
  const u = new SpeechSynthesisUtterance(text)
  u.lang = 'en-IN'
  u.rate = 0.95
  window.speechSynthesis.speak(u)
  return true
}

export const stopReading = () => window.speechSynthesis?.cancel()
