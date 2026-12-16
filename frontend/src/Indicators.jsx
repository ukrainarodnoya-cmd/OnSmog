import { portalWords } from './portalWords'

const labels = {
  ru: {
    fan: 'Вентилятор',
    damper: 'Заслонка',
    scale: 'Условная шкала симуляции от 0 до 100',
    hold: 'Штатный режим',
    show_oxygen_deficiency: 'Недостаток кислорода',
    show_overheating: 'Перегрев',
    return_to_normal: 'Возврат к норме',
    warning: 'Предупреждение',
    critical: 'Критично',
    info: 'Информация',
    recent: 'Недавние события',
    oxygen_deficiency_detected: 'Обнаружен недостаток кислорода',
    overheating_detected: 'Обнаружен перегрев',
    prediction_unavailable: 'Прогноз недоступен',
    control_unavailable: 'Индикаторы недоступны',
    simulation_data_unavailable: 'Данные симуляции недоступны',
    alert_processing_unavailable: 'Сбой обработки уведомлений',
  },
  en: {
    fan: 'Fan',
    damper: 'Damper',
    scale: 'Simulated indicators on a scale of 0 to 100',
    hold: 'Steady operation',
    show_oxygen_deficiency: 'Oxygen deficiency',
    show_overheating: 'Overheating',
    return_to_normal: 'Returned to normal operation',
    warning: 'Warning',
    critical: 'Critical',
    info: 'Info',
    recent: 'Recent events',
  },
  ky: {
    fan: 'Желдеткич',
    damper: 'Жапкыч',
    scale: 'Симуляциянын шарттуу шкаласы 0дөн 100гө чейин',
    hold: 'Кадимки режим',
    show_oxygen_deficiency: 'Кычкылтек жетишсиз',
    show_overheating: 'Ашыкча ысып кетүү',
    return_to_normal: 'Кадимки абалга келди',
    warning: 'Эскертүү',
    critical: 'Олуттуу',
    info: 'Маалымат',
    recent: 'Акыркы окуялар',
    oxygen_deficiency_detected: 'Кычкылтек жетишсиздиги аныкталды',
    overheating_detected: 'Ашыкча ысып кетүү аныкталды',
    prediction_unavailable: 'Божомол жеткиликсиз',
    control_unavailable: 'Индикаторлор жеткиликсиз',
    simulation_data_unavailable: 'Симуляциянын маалыматтары жеткиликсиз',
    alert_processing_unavailable: 'Билдирмелерди иштетүүдө ката кетти',
  },
}

export function Indicators({ control, lang }) {
  const t = labels[lang]
  return (
    <>
      <p>{t[control.action] ?? control.action}</p>
      <div className="oa-detail-grid oa-indicators">
        {[
          [t.fan, control.fan_speed],
          [t.damper, control.damper_position],
        ].map(([title, value]) => (
          <div key={title}>
            <span>{title}</span>
            <b>{value}</b>
            <progress value={value} max="100" aria-label={title} />
          </div>
        ))}
      </div>
      <p className="os-small">{t.scale}</p>
    </>
  )
}

function AlertRow({ alert, lang }) {
  const t = labels[lang]
  const time = new Date(alert.timestamp).toLocaleTimeString('en-GB', { timeZone: 'Asia/Bishkek' })
  return (
    <div className={'oa-event ' + alert.level}>
      <div>
        <strong>{t[alert.level] ?? alert.level}</strong>
        <time dateTime={alert.timestamp}>{time}</time>
      </div>
      {t[alert.code] ?? alert.message}
    </div>
  )
}

export function Alerts({ alerts, history = [], lang }) {
  const w = portalWords(lang)
  // A return-to-normal notice can last less than the gap between polls.
  const active = new Set(alerts?.map((a) => a.id))
  const recent = new Map()
  for (const row of history) {
    for (const alert of row.alerts ?? []) {
      if (alert.id && !active.has(alert.id)) recent.set(alert.id, alert)
    }
  }
  return (
    <>
      <div aria-live="polite">
        {alerts?.length ? (
          alerts.map((a) => <AlertRow key={a.id ?? a.timestamp} alert={a} lang={lang} />)
        ) : (
          <p>{alerts ? w.noalerts : w.nodata}</p>
        )}
      </div>
      {recent.size > 0 && (
        <details className="oa-events">
          <summary>
            {labels[lang].recent} · {recent.size}
          </summary>
          {[...recent.values()].reverse().map((a) => (
            <AlertRow key={a.id} alert={a} lang={lang} />
          ))}
        </details>
      )}
      <p className="os-small">{w.safety}</p>
    </>
  )
}
