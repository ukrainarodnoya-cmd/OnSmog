// Static examples are opt-in. A network failure must never switch data sources.
export const API_BASE = (import.meta.env?.VITE_API_BASE_URL || 'http://localhost:8000').replace(/\/+$/, '')
export const DEFAULT_MODE = import.meta.env?.VITE_DATA_MODE === 'mock' ? 'mock' : 'api'
const keys = [
  'flue_temperature',
  'co_ppm',
  'oxygen_percent',
  'water_supply',
  'water_return',
  'temp_rate',
  'co_rate',
]
const scenarios = {
  normal: {
    state: 'normal',
    rows: [
      [174, 110, 8.3, 65, 54, 0.2, 0],
      [176, 114, 8.2, 65.2, 54.1, 0.2, 4],
      [178, 112, 8.1, 65.4, 54.2, 0.2, -2],
      [177, 108, 8.2, 65.4, 54.4, 0, -4],
      [179, 115, 8.1, 65.6, 54.5, 0.2, 7],
      [180, 116, 8.2, 65.8, 54.6, 0.2, 1],
    ],
  },
  oxygen_deficiency: {
    state: 'oxygen_deficient',
    rows: [
      [180, 150, 8, 66, 55, 0.1, 0],
      [178, 230, 6.8, 66.1, 55.1, 0.1, 80],
      [175, 410, 5.4, 66.1, 55.2, 0, 180],
      [171, 640, 4.2, 66, 55.3, -0.1, 230],
      [168, 820, 3.8, 65.8, 55.4, -0.2, 180],
      [165, 950, 3.2, 65.5, 55.5, -0.3, 130],
    ],
  },
  overheating: {
    state: 'overheating',
    rows: [
      [190, 120, 8.3, 72, 61, 0.3, 0],
      [205, 132, 8.4, 74, 62, 2, 12],
      [220, 141, 8.5, 77, 64, 3, 9],
      [240, 150, 8.6, 81, 66, 4, 9],
      [255, 163, 8.7, 85, 68, 4, 13],
      [270, 175, 8.8, 89, 70, 4, 12],
    ],
  },
  recovery: {
    state: 'normal',
    rows: [
      [195, 900, 3.5, 78, 67, -0.3, 0],
      [191, 750, 4.5, 77, 66.8, -1, -150],
      [188, 580, 5.5, 76, 66.5, -1, -170],
      [185, 390, 6.5, 75, 66, -1, -190],
      [182, 220, 7.5, 74, 65.8, -1, -170],
      [180, 120, 8.2, 73, 65.4, -1, -100],
    ],
  },
}
const origin = Date.parse('2026-12-15T06:00:00Z')
function fixture(scenario, running = false) {
  const sample = scenarios[scenario]
  const history = sample.rows.map((row, i) => ({
    timestamp: new Date(origin + i * 1000).toISOString(),
    sensors: Object.fromEntries(keys.map((k, j) => [k, row[j]])),
  }))
  return {
    state: {
      ...history.at(-1),
      running,
      scenario,
      ai: { state: sample.state, confidence: null, probabilities: null },
      control: null,
      alerts: [],
    },
    history,
    system: { predictor_mode: 'mock' },
    health: { status: 'mock' },
  }
}
let mock = fixture('normal')

export function predictor(system, mode) {
  if (mode === 'mock') return 'mock'
  if (system?.predictor_mode === 'onnx' && system.model_available) return 'rf'
  if (system?.predictor_mode === 'threshold') return 'baseline'
  return 'unknownMode'
}

async function request(path, { signal, method = 'GET', body } = {}) {
  const timeout = AbortSignal.timeout(4500)
  const response = await fetch(API_BASE + path, {
    method,
    signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
    cache: 'no-store',
    headers: { Accept: 'application/json', ...(body && { 'Content-Type': 'application/json' }) },
    body: body && JSON.stringify(body),
  })
  if (!response.ok) throw new Error(`HTTP ${response.status}`)
  return response.json()
}

function validateState(state) {
  if (
    typeof state?.running !== 'boolean' ||
    !Object.hasOwn(scenarios, state.scenario) ||
    !keys.every((key) => Number.isFinite(state.sensors?.[key])) ||
    !['normal', 'oxygen_deficient', 'overheating'].includes(state.ai?.state) ||
    !Array.isArray(state.alerts) ||
    !(state.timestamp === null || Number.isFinite(Date.parse(state.timestamp)))
  ) {
    throw new Error('Invalid simulation snapshot')
  }
  return state
}

export async function readSnapshot(mode, signal, previous) {
  if (mode === 'mock') return mock
  if (!previous) {
    const health = await request('/api/health', { signal })
    if (health?.status !== 'ok') throw new Error('API unavailable')
  }
  const system = previous?.system ?? (await request('/api/system?details=true', { signal }))
  const state = validateState(await request('/api/state', { signal }))
  let history = previous?.history ?? []
  if (state.timestamp === null) {
    history = []
  } else if (history.at(-1)?.timestamp !== state.timestamp) {
    const rows = await request('/api/history?limit=60', { signal })
    if (!Array.isArray(rows)) throw new Error('Invalid measurement history')
    // The clock can advance or another client can reset between the two GETs.
    // Match the original UTC strings, including any sub-millisecond precision.
    const last = rows.findLastIndex((row) => row.timestamp === state.timestamp)
    if (last < 0) {
      const latest = validateState(await request('/api/state', { signal }))
      return { system, state: latest, history: [] }
    }
    history = rows.slice(0, last + 1)
  }
  return { state, history, system }
}

export async function sendAction(mode, action, scenario) {
  if (mode === 'mock') {
    if (action === 'scenario') mock = fixture(scenario, mock.state.running)
    else if (action === 'reset') mock = fixture('normal')
    else mock = { ...mock, state: { ...mock.state, running: action === 'start' } }
    return mock
  }
  const select = action === 'scenario'
  const state = validateState(
    await request(select ? '/api/scenario' : '/api/simulation/' + action, {
      method: 'POST',
      body: select ? { scenario } : undefined,
    }),
  )
  return { state }
}
