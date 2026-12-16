import { useId, useState } from 'react'
import {
  Activity,
  AlertTriangle,
  BrainCircuit,
  ChevronDown,
  Cloud,
  Flame,
  Gauge,
  Play,
  Pause,
  RotateCcw,
  Thermometer,
  Waves,
  Wind,
  WifiOff,
} from 'lucide-react'
import { AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts'
import { translations } from './i18n'
import { portalWords } from './portalWords'
import { Alerts, Indicators } from './Indicators'
import { API_BASE, predictor } from './api'

const copy = {
  ru: {
    title: 'Аналитика котла',
    subtitle: 'Температура, горение и история работы',
    summary: 'Состояние горения',
    unknown: 'Состояние пока не определено.',
    main: 'Основные показатели',
    water: 'Температура воды на выходе из котла.',
    co: 'Угарный газ в дымовых газах, не в комнате.',
    oxygen: 'Доля кислорода в дымовых газах.',
    more: 'Все показатели и детали анализа',
    history: 'Как меняются показатели',
    choose: 'Выбрать показатель',
    model: 'Режим анализа',
    mock: 'Пример ответа',
    baseline: 'Пороговый анализ',
    rf: 'Random Forest',
    unknownMode: 'Не подтверждён',
    advice: 'Индикаторы симуляции',
    noAdvice: 'Индикаторы недоступны.',
    test: 'Демонстрация работы',
    testDesc: 'Выберите ситуацию и посмотрите, как меняются показатели.',
    connection: 'Источник данных',
    mockDesc: 'Фиксированные примеры. Датчики и модель не подключены.',
    apiDesc: 'Программная симуляция на сервере, не реальный котёл.',
    disclaimer: 'Снижение выбросов и экономия топлива пока не подтверждены.',
    coShort: 'CO в дыме',
    oxygenShort: 'Кислород в дыме',
    supplyShort: 'Температура подачи',
    flueShort: 'Температура дымовых газов',
    noPhysical: 'Физический котёл не подключён.',
    stale: 'Связь потеряна. Последние данные могут быть устаревшими.',
    conf: 'Уверенность модели',
  },
  en: {
    title: 'Boiler analytics',
    subtitle: 'Temperature, combustion and operating history',
    summary: 'Combustion status',
    unknown: 'The status is not yet available.',
    main: 'Key readings',
    water: 'Water temperature at the boiler outlet.',
    co: 'Carbon monoxide in flue gas, not room air.',
    oxygen: 'Oxygen concentration in flue gas.',
    more: 'All readings and analysis details',
    history: 'How readings change',
    choose: 'Select a reading',
    model: 'Analysis mode',
    mock: 'Example response',
    baseline: 'Threshold analysis',
    rf: 'Random Forest',
    unknownMode: 'Unconfirmed',
    advice: 'Simulation indicators',
    noAdvice: 'Indicators unavailable.',
    test: 'Try the demo',
    testDesc: 'Choose a situation and see how the readings change.',
    connection: 'Data source',
    mockDesc: 'Fixed examples. Sensors and model are not connected.',
    apiDesc: 'Server software simulation, not a real boiler.',
    disclaimer: 'Emission reductions and fuel savings are not verified.',
    coShort: 'CO in flue gas',
    oxygenShort: 'Oxygen in flue gas',
    supplyShort: 'Supply temperature',
    flueShort: 'Flue gas temperature',
    noPhysical: 'No physical boiler connected.',
    stale: 'Connection lost. Last readings may be outdated.',
    conf: 'Model confidence',
  },
  ky: {
    title: 'Казандын талдоосу',
    subtitle: 'Температура, күйүү жана иштөө тарыхы',
    summary: 'Күйүү абалы',
    unknown: 'Абал азырынча аныктала элек.',
    main: 'Негизги көрсөткүчтөр',
    water: 'Казандан чыккан суунун температурасы.',
    co: 'Бөлмөдөгү эмес, түтүн газындагы ис газы.',
    oxygen: 'Түтүн газындагы кычкылтектин үлүшү.',
    more: 'Бардык көрсөткүчтөр жана талдоо маалыматы',
    history: 'Көрсөткүчтөрдүн өзгөрүшү',
    choose: 'Көрсөткүчтү тандоо',
    model: 'Талдоо режими',
    mock: 'Үлгү жооп',
    baseline: 'Чектүү маанилер боюнча талдоо',
    rf: 'Random Forest',
    unknownMode: 'Ырасталган эмес',
    advice: 'Симуляциянын индикаторлору',
    noAdvice: 'Индикаторлор жеткиликсиз.',
    test: 'Иштөөсүн сыноо',
    testDesc: 'Кырдаалды тандап, көрсөткүчтөрдүн өзгөрүшүн көрүңүз.',
    connection: 'Маалымат булагы',
    mockDesc: 'Туруктуу үлгүлөр. Датчиктер жана модель туташкан эмес.',
    apiDesc: 'Сервердик программалык симуляция, чыныгы казан эмес.',
    disclaimer: 'Чыгындылардын азайышы жана отундун үнөмдөлүшү ырасталган эмес.',
    coShort: 'Түтүндөгү CO',
    oxygenShort: 'Түтүндөгү кычкылтек',
    supplyShort: 'Берүү температурасы',
    flueShort: 'Түтүн газынын температурасы',
    noPhysical: 'Чыныгы казан туташкан эмес.',
    stale: 'Байланыш үзүлдү. Акыркы маалыматтар эскирген болушу мүмкүн.',
    conf: 'Моделдин ишеним деңгээли',
  },
}
const metrics = [
  {
    key: 'water_supply',
    label: 'Температура подачи',
    short: 'supplyShort',
    help: 'water',
    unit: '°C',
    icon: Thermometer,
    color: '#187b70',
  },
  {
    key: 'co_ppm',
    label: 'Угарный газ · CO',
    short: 'coShort',
    help: 'co',
    unit: 'ppm',
    icon: Cloud,
    color: '#b36a2e',
  },
  {
    key: 'oxygen_percent',
    label: 'Кислород · O₂',
    short: 'oxygenShort',
    help: 'oxygen',
    unit: '%',
    icon: Wind,
    color: '#287baf',
  },
  { key: 'water_return', label: 'Температура обратки', unit: '°C', icon: Waves, color: '#327a92' },
  {
    key: 'flue_temperature',
    label: 'Дымовые газы',
    short: 'flueShort',
    unit: '°C',
    icon: Flame,
    color: '#b36a2e',
  },
  { key: 'temp_rate', label: 'Скорость изменения t°', unit: '°C/s', icon: Activity, color: '#187b70' },
  { key: 'co_rate', label: 'Скорость изменения CO', unit: 'ppm/s', icon: Gauge, color: '#7653a6' },
]
const classes = {
  normal: 'Нормальное горение',
  oxygen_deficient: 'Недостаток кислорода',
  overheating: 'Перегрев',
}
const scenarios = [
  ['normal', 'Нормальное горение'],
  ['oxygen_deficiency', 'Недостаток кислорода'],
  ['overheating', 'Перегрев'],
  ['recovery', 'Восстановление'],
]
const locale = { ru: 'ru-RU', en: 'en-US', ky: 'ky-KG' }
const format = (v, lang) =>
  typeof v === 'number' && Number.isFinite(v)
    ? v.toLocaleString(locale[lang], { maximumFractionDigits: 2 })
    : '—'
const time = (v) => {
  if (v == null) return '—'
  const d = new Date(v)
  return Number.isNaN(d.getTime())
    ? String(v)
    : d.toLocaleTimeString('en-GB', { hour12: false, timeZone: 'Asia/Bishkek' })
}
const unit = (m, lang) => (lang === 'en' ? m.unit : m.unit.replace('/s', '/с'))
function Chart({ metric, history, lang, label, t }) {
  const id = useId()
  const data = (history ?? [])
    .map((r) => ({ time: time(r.timestamp), v: r.sensors?.[metric.key] }))
    .filter((r) => typeof r.v === 'number' && Number.isFinite(r.v))
  return (
    <div className="oa-chart">
      {data.length ? (
        <ResponsiveContainer width="100%" height="100%">
          <AreaChart data={data} margin={{ top: 12, right: 10, bottom: 0, left: 0 }}>
            <defs>
              <linearGradient id={`oa-${id}`} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor={metric.color} stopOpacity={0.2} />
                <stop offset="100%" stopColor={metric.color} stopOpacity={0.015} />
              </linearGradient>
            </defs>
            <CartesianGrid stroke="#e4eeed" vertical={false} strokeDasharray="4 4" />
            <XAxis
              dataKey="time"
              minTickGap={32}
              tick={{ fontSize: 11, fill: '#62787c' }}
              axisLine={false}
              tickLine={false}
            />
            <YAxis
              width={47}
              domain={['auto', 'auto']}
              tick={{ fontSize: 11, fill: '#62787c' }}
              axisLine={false}
              tickLine={false}
            />
            <Tooltip
              contentStyle={{
                background: '#fff',
                border: '1px solid #d7e5e6',
                borderRadius: 12,
                fontSize: 12,
                color: '#193238',
              }}
              formatter={(v) => [`${format(v, lang)} ${unit(metric, lang)}`, label]}
            />
            <Area
              type="linear"
              dataKey="v"
              stroke={metric.color}
              strokeWidth={2.5}
              fill={`url(#oa-${id})`}
              dot={data.length === 1}
              activeDot={{ r: 4 }}
              isAnimationActive={false}
            />
          </AreaChart>
        </ResponsiveContainer>
      ) : (
        <p className="oa-empty">{t('Нет истории измерений')}</p>
      )}
    </div>
  )
}
export default function Analytics({ lang, snapshot, mode, changeMode, status, act, busy, error }) {
  const w = copy[lang] ?? copy.ru,
    p = portalWords(lang),
    t = (k) => translations[k]?.[lang] ?? k,
    label = (m) => (m.short ? w[m.short] : t(m.label)),
    [selected, setSelected] = useState('water_supply')
  const state = snapshot?.state,
    s = state?.sensors ?? {},
    ai = state?.ai,
    cls = ai?.state,
    known = Object.hasOwn(classes, cls),
    kind = predictor(snapshot?.system, mode),
    conf =
      kind === 'rf' && typeof ai?.confidence === 'number' && ai.confidence >= 0 && ai.confidence <= 1
        ? ai.confidence
        : null,
    metric = metrics.find((m) => m.key === selected) ?? metrics[0],
    disabled = busy || status !== 'ok'
  return (
    <>
      <div className="os-top">
        <div>
          <div className="os-location">
            {p.myboiler} · ONS-001 · {p.demoTag}
          </div>
          <h1>{w.title}</h1>
          <p>{w.subtitle}</p>
        </div>
        <span className="os-demo">
          <span className="os-dot" />
          {p.demoTag}
        </span>
      </div>
      <section className={'oa-summary ' + (known && cls === 'normal' ? 'good' : known ? 'warn' : '')}>
        <div className="oa-summary-icon">
          <Flame size={25} />
        </div>
        <div>
          <span>{w.summary}</span>
          <h2>{known ? t(classes[cls]) : p.nodata}</h2>
          <p>
            {mode === 'mock' ? (
              w.mockDesc
            ) : kind === 'rf' && known ? (
              <>
                Random Forest · {w.conf} {conf === null ? '—' : format(conf * 100, lang) + '%'}
              </>
            ) : kind === 'baseline' ? (
              t('Пороговый режим. Значения 0/1 не являются уверенностью ML.')
            ) : (
              w.unknown
            )}
          </p>
        </div>
      </section>
      <div className="oa-source">
        <span>
          {t('Последнее измерение')} · {time(state?.timestamp)} · UTC+6
        </span>
        <span>
          {status === 'loading'
            ? t('Подключение')
            : status === 'error'
              ? t('API недоступен')
              : mode === 'mock'
                ? p.mock
                : p.server}
        </span>
      </div>
      {status === 'error' && (
        <div role="alert" className="os-note">
          <WifiOff size={20} />
          {w.stale}
        </div>
      )}
      <h2>{w.main}</h2>
      <div className="oa-readings">
        {metrics.slice(0, 3).map((m) => (
          <button
            type="button"
            className={'oa-reading ' + (selected === m.key ? 'selected' : '')}
            key={m.key}
            onClick={() => setSelected(m.key)}
            aria-pressed={selected === m.key}
          >
            <m.icon size={21} style={{ color: m.color }} />
            <span>{label(m)}</span>
            <strong>
              {format(s[m.key], lang)} <small>{unit(m, lang)}</small>
            </strong>
            <span className="oa-help">{w[m.help]}</span>
          </button>
        ))}
      </div>
      <section className="os-section oa-history">
        <div className="oa-section-head">
          <div>
            <h2>{w.history}</h2>
            <p>
              {t('История измерений')} · {unit(metric, lang)}
            </p>
          </div>
          <select aria-label={w.choose} value={selected} onChange={(e) => setSelected(e.target.value)}>
            {metrics.map((m) => (
              <option key={m.key} value={m.key}>
                {label(m)}
              </option>
            ))}
          </select>
        </div>
        <Chart metric={metric} history={snapshot?.history} lang={lang} label={label(metric)} t={t} />
      </section>
      <section className="os-section">
        <h2>{w.advice}</h2>
        {state?.control ? <Indicators control={state.control} lang={lang} /> : <p>{w.noAdvice}</p>}
        <div className="oa-alerts">
          <h2>
            <AlertTriangle size={17} />
            {p.alerts}
          </h2>
          <Alerts alerts={state?.alerts} history={snapshot?.history} lang={lang} />
        </div>
      </section>
      <details className="os-section oa-details">
        <summary>
          <BrainCircuit size={21} />
          <span>{w.more}</span>
          <ChevronDown size={18} />
        </summary>
        <div className="oa-detail-content">
          <div className="oa-detail-grid">
            {metrics.map((m) => (
              <div key={m.key}>
                <span>{label(m)}</span>
                <b>
                  {format(s[m.key], lang)} {unit(m, lang)}
                </b>
              </div>
            ))}
          </div>
          <h2>
            {w.model} · {w[kind]}
          </h2>
          {kind === 'rf' ? (
            <>
              <p>
                {w.conf}: {conf === null ? '—' : `${format(conf * 100, lang)}%`}
              </p>
              {ai?.probabilities &&
                Object.keys(classes)
                  .map((k) => [k, ai.probabilities[k]])
                  .map(
                    ([k, v]) =>
                      typeof v === 'number' &&
                      v >= 0 &&
                      v <= 1 && (
                        <div className="oa-prob" key={k}>
                          <span>{t(classes[k] ?? k)}</span>
                          <b>{format(v * 100, lang)}%</b>
                        </div>
                      ),
                  )}
              <p className="os-small">{t('Вероятность класса не гарантирует безопасность котла.')}</p>
            </>
          ) : (
            <p>
              {kind === 'mock'
                ? w.mockDesc
                : kind === 'baseline'
                  ? t('Пороговый режим. Значения 0/1 не являются уверенностью ML.')
                  : t('Режим модели должен подтвердить Backend.')}
            </p>
          )}
        </div>
      </details>
      <section className="os-section">
        <div className="oa-section-head">
          <h2>{w.test}</h2>
          <span className="oa-run">
            {status !== 'ok' ? p.nodata : state?.running ? p.running : p.stopped}
          </span>
        </div>
        <p>{w.testDesc}</p>
        <div className="os-scenarios">
          {scenarios.map(([key, text]) => (
            <button
              key={key}
              type="button"
              disabled={disabled}
              aria-pressed={state?.scenario === key}
              className={state?.scenario === key ? 'selected' : ''}
              onClick={() => act('scenario', key)}
            >
              {t(text)}
            </button>
          ))}
        </div>
        <div className="oa-controls">
          {[
            ['start', Play, 'Запуск'],
            ['pause', Pause, 'Пауза'],
            ['reset', RotateCcw, 'Сброс'],
          ].map(([key, Icon, text]) => (
            <button
              key={key}
              type="button"
              disabled={disabled}
              onClick={() => act(key)}
              className={key === 'start' ? 'primary' : ''}
            >
              <Icon size={16} />
              {t(text)}
            </button>
          ))}
        </div>
        {mode === 'mock' && (
          <p className="os-small">
            {t('В демо кнопки меняют состояние макета; показания остаются фиксированными.')}
          </p>
        )}
        {error && (
          <p role="alert" className="os-error">
            {p.error}: {error}
          </p>
        )}
      </section>
      <section className="os-section">
        <h2>{w.connection}</h2>
        <p>{mode === 'mock' ? w.mockDesc : w.apiDesc}</p>
        <p className="os-small">
          {mode === 'api'
            ? `${API_BASE} · ${status === 'ok' ? t('API подключён') : status === 'error' ? t('API недоступен') : t('Подключение')}`
            : ''}
        </p>
        <button
          disabled={busy}
          className="os-secondary"
          onClick={() => changeMode(mode === 'mock' ? 'api' : 'mock')}
        >
          {mode === 'mock' ? t('Подключить API') : t('Демо-режим')}
        </button>
      </section>
      <div className="os-note">
        <AlertTriangle size={18} />
        <div>
          {w.noPhysical}
          <p>{w.disclaimer}</p>
        </div>
      </div>
    </>
  )
}
