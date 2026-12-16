import assert from 'node:assert/strict'
import test from 'node:test'
import { DEFAULT_MODE, predictor, readSnapshot, sendAction } from '../src/api.js'

const state = {
  running: true,
  scenario: 'oxygen_deficiency',
  timestamp: '2026-12-16T09:00:00.123400Z',
  sensors: {
    flue_temperature: 240,
    co_ppm: 100,
    oxygen_percent: 8,
    water_supply: 70,
    water_return: 55,
    temp_rate: 0,
    co_rate: 0,
  },
  ai: { state: 'normal', confidence: 1, probabilities: { normal: 1, overheating: 0, oxygen_deficient: 0 } },
  control: { fan_speed: 50, damper_position: 50, action: 'hold' },
  alerts: [],
}
const system = { predictor_mode: 'onnx', model_available: true }

function server(t, ...responses) {
  const calls = []
  t.mock.method(globalThis, 'fetch', async (url, init) => {
    calls.push([url.replace('http://localhost:8000', ''), init.method, init.body])
    const next = responses.shift()
    assert.notEqual(next, undefined, 'Unexpected request')
    return next instanceof Response ? next : Response.json(next)
  })
  return calls
}

test('API by default, trained scores only when the backend confirms the model', () => {
  assert.equal(DEFAULT_MODE, 'api')
  assert.equal(predictor(system, 'api'), 'rf')
  assert.equal(predictor({ ...system, model_available: false }, 'api'), 'unknownMode')
  assert.equal(predictor({ predictor_mode: 'threshold' }, 'api'), 'baseline')
  assert.equal(predictor(system, 'mock'), 'mock')
})

test('keeps full UTC precision and excludes ticks newer than the displayed state', async (t) => {
  const newer = { ...state, timestamp: '2026-12-16T09:00:00.123500Z' }
  const calls = server(t, { status: 'ok' }, system, state, [state, newer], { ...state, running: false })
  const first = await readSnapshot('api')
  assert.deepEqual(first.history, [state])
  assert.equal(first.state.ai.state, 'normal')
  const paused = await readSnapshot('api', undefined, first)
  assert.equal(paused.state.running, false)
  assert.equal(paused.history, first.history)
  assert.deepEqual(
    calls.map(([path]) => path),
    ['/api/health', '/api/system?details=true', '/api/state', '/api/history?limit=60', '/api/state'],
  )
})

test('clears old history when another client resets between reads', async (t) => {
  const reset = { ...state, timestamp: null, running: false, scenario: 'normal' }
  server(t, state, [], reset)
  const result = await readSnapshot('api', undefined, { system, history: [] })
  assert.deepEqual(result.history, [])
  assert.deepEqual(result.state, reset)
})

test('uses the server response for all lifecycle commands and sends the scenario key', async (t) => {
  const calls = server(t, state, state, state, state)
  for (const action of ['scenario', 'start', 'pause', 'reset']) {
    const result = await sendAction('api', action, 'oxygen_deficiency')
    assert.deepEqual(result.state, state)
  }
  assert.deepEqual(calls, [
    ['/api/scenario', 'POST', '{"scenario":"oxygen_deficiency"}'],
    ['/api/simulation/start', 'POST', undefined],
    ['/api/simulation/pause', 'POST', undefined],
    ['/api/simulation/reset', 'POST', undefined],
  ])
})

test('HTTP errors and invalid payloads never select demo data', async (t) => {
  server(t, new Response(null, { status: 503 }), { ...state, sensors: {} })
  await assert.rejects(readSnapshot('api'), /503/)
  await assert.rejects(readSnapshot('api', undefined, { system }), /Invalid simulation snapshot/)
})

test('static preview uses no network calls', async (t) => {
  const calls = server(t)
  assert.equal((await readSnapshot('mock')).system.predictor_mode, 'mock')
  await sendAction('mock', 'scenario', 'overheating')
  assert.equal((await readSnapshot('mock')).state.ai.state, 'overheating')
  await sendAction('mock', 'reset')
  assert.equal(calls.length, 0)
})
