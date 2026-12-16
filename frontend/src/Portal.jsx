import { useState } from 'react'
import {
  Flame,
  Thermometer,
  Activity,
  Radio,
  UserCircle,
  Plus,
  WifiOff,
  MapPin,
  ChevronRight,
  LogOut,
  House,
  ArrowLeft,
  ChartNoAxesCombined,
  Droplets,
  Wind,
  CircleHelp,
  X,
} from 'lucide-react'
import { portalWords } from './portalWords'
import { Alerts } from './Indicators'
const navItems = (w) => [
  ['home', w.home, House],
  ['devices', w.devices, Flame],
  ['analytics', w.analytics, ChartNoAxesCombined],
  ['account', w.account, UserCircle],
]
const locale = { ru: 'ru-RU', en: 'en-US', ky: 'ky-KG' }
const fmt = (v, lang) =>
  typeof v === 'number' && Number.isFinite(v)
    ? v.toLocaleString(locale[lang], { maximumFractionDigits: 1 })
    : '—'
function BoilerIcon() {
  return (
    <svg viewBox="0 0 80 88" className="os-boiler" aria-hidden="true">
      <rect x="18" y="10" width="44" height="69" rx="8" fill="#e2eceb" stroke="#9db4b5" strokeWidth="1.5" />
      <rect x="25" y="19" width="30" height="15" rx="3" fill="#253e42" />
      <circle cx="48" cy="26" r="2" fill="#70e4c6" />
      <rect x="25" y="42" width="30" height="25" rx="5" fill="#b9cfce" />
      <path d="M40 62c-7 0-10-8-4-13 0 4 3 4 4 5 3-3 3-5 3-8 7 8 5 16-3 16Z" fill="#597879" />
      <path d="M29 10V3m22 7V3M25 79v5m30-5v5" stroke="#829e9f" strokeWidth="5" strokeLinecap="round" />
    </svg>
  )
}
function Readout({ value, unit, lang }) {
  return (
    <span className="os-number">
      {fmt(value, lang)}
      <small>{unit}</small>
    </span>
  )
}
export function Portal({
  lang,
  setLang,
  page,
  setPage,
  session,
  setSession,
  device,
  setDevice,
  state,
  connection,
  mode,
  act,
  busy,
  error,
  children,
}) {
  const w = portalWords(lang),
    [pair, setPair] = useState(false),
    [code, setCode] = useState(''),
    [bad, setBad] = useState(false)
  const s = connection === 'ok' ? state : null,
    sensors = s?.sensors ?? {},
    cls = s?.ai?.state,
    known = ['normal', 'oxygen_deficient', 'overheating'].includes(cls),
    status = known ? w[cls] : w.nodata,
    tone =
      cls === 'normal'
        ? 'good'
        : cls === 'overheating'
          ? 'hot'
          : cls === 'oxygen_deficient'
            ? 'warning'
            : 'neutral'
  const openPair = () => {
    setSession(true)
    setCode('')
    setBad(false)
    setPair(true)
  }
  const submit = (e) => {
    e.preventDefault()
    if (code.trim().toUpperCase() !== 'ONS-001') {
      setBad(true)
      return
    }
    setDevice(true)
    setSession(true)
    setPair(false)
    setPage('device')
  }
  const go = (next) => {
    setPair(false)
    setPage(next)
  }
  const active = page === 'device' ? 'devices' : page
  const source = connection === 'error' ? w.unavailable : mode === 'api' ? w.server : w.mock
  const last = s?.timestamp
    ? new Date(s.timestamp).toLocaleTimeString(locale[lang], {
        timeZone: 'Asia/Bishkek',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
      })
    : '—'
  const badge = (
    <span className="os-demo">
      <span className="os-dot" />
      {w.demoTag}
    </span>
  )
  const add = (
    <button className="os-add" onClick={openPair}>
      <Plus size={19} />
      {w.add}
    </button>
  )
  return (
    <div className="os-home">
      <header className="os-header">
        <div className="os-head-inner">
          <button className="os-brand" onClick={() => go('home')}>
            <span className="os-logo">
              <Flame size={24} />
            </span>
            <span>
              On<span>Smog</span>
              <small>{w.place}</small>
            </span>
          </button>
          <div className="os-head-right">
            <div className="os-lang" role="group" aria-label={w.language}>
              {[
                ['ru', 'RU'],
                ['en', 'EN'],
                ['ky', 'KG'],
              ].map(([k, l]) => (
                <button
                  key={k}
                  aria-pressed={lang === k}
                  className={lang === k ? 'selected' : ''}
                  onClick={() => setLang(k)}
                >
                  {l}
                </button>
              ))}
            </div>
            <button
              className="os-icon"
              title={w.account}
              aria-label={w.account}
              onClick={() => go('account')}
            >
              <UserCircle size={23} />
            </button>
          </div>
        </div>
      </header>
      <main className="os-main">
        {page === 'analytics' && children}
        {(page === 'home' || page === 'devices') && (
          <>
            <div className="os-top">
              <div>
                <div className="os-location">
                  <MapPin size={14} />
                  {w.place}
                </div>
                <h1>{page === 'home' ? w.myhome : w.devices}</h1>
              </div>
              <button className="os-plus" onClick={openPair} aria-label={w.add}>
                <Plus size={24} />
              </button>
            </div>
            <div className="os-subrow">
              <h2>{w.devices}</h2>
              {badge}
            </div>
            {device && session ? (
              <button className="os-device-card" onClick={() => go('device')}>
                <div className="os-device-head">
                  <BoilerIcon />
                  <div className="os-device-name">
                    <strong>{w.myboiler}</strong>
                    <small>{w.sample}</small>
                  </div>
                  <ChevronRight size={21} />
                </div>
                <div className="os-device-middle">
                  <Readout value={sensors.water_supply} unit="°C" lang={lang} />
                  <span>{w.supply}</span>
                  <span className={'os-status ' + tone}>
                    <span className="os-dot" />
                    {status}
                  </span>
                </div>
                <div className="os-device-bottom">
                  <span>
                    <Droplets size={17} />
                    {w.return}
                    <b>{fmt(sensors.water_return, lang)} °C</b>
                  </span>
                  <span>
                    <Activity size={17} />
                    {w.co}
                    <b>{fmt(sensors.co_ppm, lang)} ppm</b>
                  </span>
                </div>
                <div className="os-card-note">
                  {source} · {w.noLink}
                </div>
              </button>
            ) : (
              <div className="os-empty">
                <BoilerIcon />
                <h2>{w.empty}</h2>
                <p>{w.emptydesc}</p>
              </div>
            )}
            {add}
            <div className="os-note">
              <CircleHelp size={18} />
              <div>
                <strong>{w.demo}</strong>
                <p>{w.info}</p>
              </div>
            </div>
          </>
        )}
        {page === 'device' && (
          <>
            {!device || !session ? (
              <div className="os-empty">
                <h2>{w.empty}</h2>
                {add}
              </div>
            ) : (
              <>
                <div className="os-top">
                  <div>
                    <button className="os-back" onClick={() => go('home')}>
                      <ArrowLeft size={17} />
                      {w.back}
                    </button>
                    <h1>{w.myboiler}</h1>
                  </div>
                  {badge}
                </div>
                <section className={'os-hero ' + tone}>
                  <div className="os-hero-top">
                    <span>
                      <Radio size={15} />
                      {source}
                    </span>
                    <span>ONS-001</span>
                  </div>
                  <div className="os-gauge">
                    <svg viewBox="0 0 300 216" aria-hidden="true">
                      <path
                        d="M34 190 A130 130 0 1 1 266 190"
                        fill="none"
                        stroke="currentColor"
                        strokeOpacity=".18"
                        strokeWidth="7"
                        strokeLinecap="round"
                      />
                      <path
                        d="M34 190 A130 130 0 1 1 266 190"
                        fill="none"
                        stroke="currentColor"
                        strokeOpacity=".9"
                        strokeWidth="3"
                        strokeLinecap="round"
                      />
                    </svg>
                    <div className="os-gauge-content">
                      <Thermometer size={24} />
                      <Readout value={sensors.water_supply} unit="°C" lang={lang} />
                      <span>{w.supply}</span>
                    </div>
                  </div>
                  <div className="os-hero-state">
                    <Flame size={19} />
                    {status}
                  </div>
                  <div className="os-hero-bottom">
                    <span>
                      {w.last} · {last}
                    </span>
                    <span>{!s ? w.nodata : s.running ? w.running : w.stopped}</span>
                  </div>
                </section>
                <div className="os-tiles">
                  {[
                    [Droplets, w.return, 'water_return', '°C'],
                    [Wind, w.oxygen, 'oxygen_percent', '%'],
                    [Activity, w.co, 'co_ppm', 'ppm'],
                    [
                      Flame,
                      lang === 'en'
                        ? 'Flue gas temperature'
                        : lang === 'ky'
                          ? 'Түтүн газынын температурасы'
                          : 'Температура дымовых газов',
                      'flue_temperature',
                      '°C',
                    ],
                  ].map(([Icon, label, key, unit]) => (
                    <div key={key} className="os-tile">
                      <Icon size={21} />
                      <span>{label}</span>
                      <Readout value={sensors[key]} unit={unit} lang={lang} />
                    </div>
                  ))}
                </div>
                <section className="os-section">
                  <h2>{w.scenario}</h2>
                  <div className="os-scenarios">
                    {['normal', 'oxygen_deficiency', 'overheating', 'recovery'].map((k) => (
                      <button
                        key={k}
                        disabled={busy || connection !== 'ok'}
                        aria-pressed={s?.scenario === k}
                        className={s?.scenario === k ? 'selected' : ''}
                        onClick={() => act('scenario', k)}
                      >
                        {w[k]}
                      </button>
                    ))}
                  </div>
                  <button
                    className="os-primary"
                    disabled={busy || connection !== 'ok'}
                    onClick={() => act(s?.running ? 'pause' : 'start')}
                  >
                    {s?.running ? w.pause : w.start}
                  </button>
                  {error && (
                    <p role="alert" className="os-error">
                      {w.error}
                    </p>
                  )}
                </section>
                <section className="os-section">
                  <h2>{w.alerts}</h2>
                  <Alerts alerts={s?.alerts} lang={lang} />
                </section>
                <button className="os-link-card" onClick={() => go('analytics')}>
                  <ChartNoAxesCombined size={24} />
                  <span>{w.details}</span>
                  <ChevronRight size={20} />
                </button>
                <div className="os-note">
                  <WifiOff size={18} />
                  <div>
                    {w.noLink}
                    <p>{w.info}</p>
                  </div>
                </div>
              </>
            )}
          </>
        )}
        {page === 'account' && (
          <>
            <h1>{w.account}</h1>
            <section className="os-section os-profile">
              <UserCircle size={46} />
              <h2>{w.profile}</h2>
              <p>{w.local}</p>
              {session ? (
                <button
                  className="os-secondary"
                  onClick={() => {
                    setSession(false)
                    setDevice(false)
                    go('home')
                  }}
                >
                  <LogOut size={17} />
                  {w.logout}
                </button>
              ) : (
                <button
                  className="os-primary"
                  onClick={() => {
                    setSession(true)
                    go('home')
                  }}
                >
                  {w.enter}
                </button>
              )}
            </section>
            <section className="os-section">
              <h2>{w.settings}</h2>
              <p>{w.language}</p>
              <div className="os-scenarios">
                {[
                  ['ru', 'Русский'],
                  ['en', 'English'],
                  ['ky', 'Кыргызча'],
                ].map(([k, l]) => (
                  <button key={k} className={lang === k ? 'selected' : ''} onClick={() => setLang(k)}>
                    {l}
                  </button>
                ))}
              </div>
              {device && (
                <button
                  className="os-secondary"
                  onClick={() => {
                    setDevice(false)
                    go('home')
                  }}
                >
                  {w.remove}
                </button>
              )}
            </section>
            <button className="os-link-card" onClick={() => go('about')}>
              <CircleHelp size={22} />
              <span>{w.help}</span>
              <ChevronRight size={19} />
            </button>
          </>
        )}
        {page === 'about' && (
          <>
            <button className="os-back" onClick={() => go('account')}>
              <ArrowLeft size={17} />
              {w.back}
            </button>
            <h1>{w.about}</h1>
            <p>{w.desc}</p>
            {[
              [w.s1, w.d1],
              [w.s2, w.d2],
              [w.s3, w.d3],
            ].map(([a, b], i) => (
              <section key={a} className="os-section">
                <h2>
                  {i + 1}. {a}
                </h2>
                <p>{b}</p>
              </section>
            ))}
            <div className="os-note">{w.notice}</div>
          </>
        )}
      </main>
      <nav className="os-nav" aria-label={w.home}>
        {navItems(w).map(([k, label, Icon]) => (
          <button
            key={k}
            aria-current={active === k ? 'page' : undefined}
            className={active === k ? 'selected' : ''}
            onClick={() => go(k)}
          >
            <Icon size={21} />
            <span>{label}</span>
          </button>
        ))}
      </nav>
      {pair && (
        <div className="os-overlay" onClick={() => setPair(false)}>
          <form
            className="os-dialog"
            role="dialog"
            aria-modal="true"
            aria-label={w.pair}
            onClick={(e) => e.stopPropagation()}
            onSubmit={submit}
          >
            <button type="button" className="os-close" aria-label={w.cancel} onClick={() => setPair(false)}>
              <X size={22} />
            </button>
            <span className="os-logo">
              <Plus size={25} />
            </span>
            <h2>{w.pair}</h2>
            <p>{w.pairHelp}</p>
            <label htmlFor="os-code">{w.code}</label>
            <input
              id="os-code"
              autoFocus
              value={code}
              onChange={(e) => {
                setCode(e.target.value)
                setBad(false)
              }}
              placeholder="ONS-001"
              autoComplete="off"
            />
            {bad && (
              <p className="os-error" role="alert">
                {w.bad}
              </p>
            )}
            <button className="os-primary" type="submit">
              {w.connect}
            </button>
          </form>
        </div>
      )}
    </div>
  )
}
