import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { translations } from './i18n'
import { Portal } from './Portal'
import { DEFAULT_MODE, readSnapshot, sendAction } from './api'

const Analytics = lazy(() => import('./Analytics'))

export default function App() {
  const [page, setPageRaw] = useState('home')
  const [session, setSession] = useState(true)
  const [device, setDevice] = useState(true)
  const setPage = (next) => {
    setPageRaw(next)
    window.scrollTo(0, 0)
  }
  const [lang, setLang] = useState(() => {
    try {
      const saved = localStorage.getItem('onsmog-language')
      return ['ru', 'en', 'ky'].includes(saved) ? saved : 'ru'
    } catch {
      return 'ru'
    }
  })
  useEffect(() => {
    document.documentElement.lang = lang
    document.title = `OnSmog — ${translations['Мониторинг горения']?.[lang] ?? 'Мониторинг горения'}`
    try {
      localStorage.setItem('onsmog-language', lang)
    } catch {}
  }, [lang])
  const [mode, setMode] = useState(DEFAULT_MODE)
  const [snapshot, setSnapshot] = useState(null)
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const actionLock = useRef(false)
  useEffect(() => {
    if (busy) return
    const controller = new AbortController()
    let timer
    let previous
    const poll = async () => {
      try {
        const data = await readSnapshot(mode, controller.signal, previous)
        if (controller.signal.aborted || actionLock.current) return
        previous = data
        setSnapshot(data)
        setStatus('ok')
      } catch {
        if (controller.signal.aborted || actionLock.current) return
        previous = undefined
        setStatus('error')
      } finally {
        if (!controller.signal.aborted && mode === 'api') timer = setTimeout(poll, 1000)
      }
    }
    poll()
    return () => {
      controller.abort()
      clearTimeout(timer)
    }
  }, [mode, busy])

  const changeMode = (next) => {
    if (actionLock.current) return
    setSnapshot(null)
    setStatus('loading')
    setError('')
    setMode(next)
  }

  const act = async (action, scenario) => {
    if (actionLock.current || status !== 'ok') return
    actionLock.current = true
    setBusy(true)
    setError('')
    try {
      const result = await sendAction(mode, action, scenario)
      setSnapshot((previous) => ({
        ...previous,
        ...result,
        history: result.state.timestamp === null ? [] : (result.history ?? previous.history),
      }))
    } catch (e) {
      setError(e.message)
    } finally {
      actionLock.current = false
      setBusy(false)
    }
  }
  const state = snapshot?.state
  return (
    <Portal
      lang={lang}
      setLang={setLang}
      mode={mode}
      act={act}
      busy={busy}
      error={error}
      page={page}
      setPage={setPage}
      session={session}
      setSession={setSession}
      device={device}
      setDevice={setDevice}
      state={state}
      connection={status}
    >
      {page === 'analytics' && (
        <Suspense fallback={<p role="status">…</p>}>
          <Analytics
            lang={lang}
            snapshot={snapshot}
            mode={mode}
            changeMode={changeMode}
            status={status}
            act={act}
            busy={busy}
            error={error}
          />
        </Suspense>
      )}
    </Portal>
  )
}
