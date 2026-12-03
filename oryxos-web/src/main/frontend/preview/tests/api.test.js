import test from 'node:test'
import assert from 'node:assert/strict'
import { createReadOnlyApi, ApiError } from '../api.js'

const json = (data, status = 200, code = 0, message = 'success') => new Response(JSON.stringify({ code, message, data, timestamp: 1 }), { status, headers: { 'content-type': 'application/json' } })
const withResponse = response => createReadOnlyApi({ fetchImpl: async () => response })

test('eight fixed GET queries, same-origin credentials, escaped identifiers, no mutation surface', async () => {
  const calls = []
  const bodies = [[], [], [], { sessionId: 's', messages: [] }, { active: 0, archived: 0, total: 0 }, '', { application: 'oryxos', providers: [] }, { status: 'ok' }]
  const api = createReadOnlyApi({ fetchImpl: async (path, options) => { calls.push({ path, options }); return json(bodies.shift()) } })
  await api.profiles(); await api.tools(); await api.sessions(); await api.session('s /?#'); await api.sessionStats(); await api.memory('文档 /?#'); await api.info(); await api.health()
  assert.deepEqual(calls.map(call => call.path), ['/api/v1/profiles', '/api/v1/tools', '/api/v1/sessions', '/api/v1/sessions/s%20%2F%3F%23', '/api/v1/sessions/stats', '/api/v1/agents/%E6%96%87%E6%A1%A3%20%2F%3F%23/memory', '/api/v1/info', '/api/v1/health'])
  for (const { options } of calls) {
    assert.equal(options.method, 'GET'); assert.equal(options.credentials, 'same-origin'); assert.equal(options.cache, 'no-store'); assert.equal(options.body, undefined)
    assert.equal(options.headers.Accept, 'application/json')
  }
  assert.deepEqual(Object.keys(api).sort(), ['health', 'info', 'memory', 'profiles', 'session', 'sessionStats', 'sessions', 'tools'].sort())
})

test('real DTOs and null optional fields are accepted without fabricating fields', async () => {
  const profile = { name: 'writer', description: null, provider: 'ollama', model: 'local', tools: ['file_read'] }
  assert.deepEqual(await withResponse(json([profile])).profiles(), [profile])
  const detail = { sessionId: 's', profileName: 'writer', messages: [{ role: 'assistant', content: null, toolCalls: [{ id: '1', name: 'file_read', argumentsJson: '{"path":"a.md"}' }], media: [] }] }
  assert.deepEqual(await withResponse(json(detail)).session('s'), detail)
  const content = '<script>alert(1)</script>\n# Memory'
  assert.equal(await withResponse(json(content)).memory('writer'), content)
})

for (const status of [400, 401, 403, 404, 503]) {
  test(`HTTP ${status}: preserves backend message and status`, async () => {
    await assert.rejects(withResponse(json(null, status, status, '后端可读错误')).tools(), error => error instanceof ApiError && error.status === status && error.message === '后端可读错误')
  })
}

test('nonzero envelope code is a failure even with HTTP 200', async () => {
  await assert.rejects(withResponse(json([], 200, 123, '拒绝查询')).profiles(), /拒绝查询/)
})

test('HTML SPA fallback, non-JSON auth and proxy errors never become successful empty data', async () => {
  for (const [status, pattern] of [[200, /代理配置/], [401, /登录/], [403, /权限/], [502, /502/]]) {
    await assert.rejects(withResponse(new Response('<html>fallback</html>', { status, headers: { 'content-type': 'text/html' } })).profiles(), pattern)
  }
})

test('malformed JSON and missing envelope are rejected', async () => {
  for (const body of ['{', '[]', '{"data":[]}', '{"code":0}', '{"code":"0","data":[]}']) {
    await assert.rejects(withResponse(new Response(body, { headers: { 'content-type': 'application/json' } })).profiles(), /格式/)
  }
})

test('bad DTOs do not cause later rendering errors', async () => {
  for (const [method, data, args] of [
    ['profiles', [{ name: 'a', tools: null }], []], ['profiles', [{ name: 'a', tools: [], model: {} }], []],
    ['tools', [{ name: 't', description: {} }], []], ['sessions', [{ sessionId: 's', profileName: 'a', messageCount: -1 }], []],
    ['session', { sessionId: 's', messages: [null] }, ['s']], ['session', { sessionId: 's', messages: [{ role: 'tool', toolCalls: [null] }] }, ['s']],
    ['memory', {}, ['a']], ['sessionStats', { active: 1, archived: 0 }, []], ['info', { application: 'oryxos', providers: [null] }, []], ['health', null, []],
  ]) await assert.rejects(withResponse(json(data))[method](...args), /格式/)
})

test('invalid identifiers never make a request', async () => {
  const api = createReadOnlyApi({ fetchImpl: () => assert.fail('must not fetch') })
  for (const id of ['', ' ', '.', '..', null]) {
    await assert.rejects(api.session(id), /标识/)
    await assert.rejects(api.memory(id), /标识/)
  }
})

const pendingFetch = (_, { signal }) => new Promise((resolve, reject) => {
  if (signal.aborted) reject(new DOMException('cancelled', 'AbortError'))
  else signal.addEventListener('abort', () => reject(new DOMException('cancelled', 'AbortError')), { once: true })
})
test('timeout gives a retryable error; parent cancellation remains AbortError', async () => {
  await assert.rejects(createReadOnlyApi({ fetchImpl: pendingFetch, timeoutMs: 10 }).health(), /超时/)
  const controller = new AbortController()
  const request = createReadOnlyApi({ fetchImpl: pendingFetch }).health(controller.signal)
  controller.abort()
  await assert.rejects(request, { name: 'AbortError' })
  await assert.rejects(createReadOnlyApi({ fetchImpl: pendingFetch }).health(controller.signal), { name: 'AbortError' })
})

test('network error is actionable and a new query can recover', async () => {
  let attempts = 0
  const api = createReadOnlyApi({ fetchImpl: async () => { if (!attempts++) throw new TypeError('offline'); return json([]) } })
  await assert.rejects(api.tools(), /无法连接服务/)
  assert.deepEqual(await api.tools(), [])
})
