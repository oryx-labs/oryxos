// Explicit protocol fixture for browser QA only. Never used by the application.
// node tests/fixture-server.mjs <optional-scenario-json-path>
// Scenario: {"mode":"normal|empty|error", "delayMs":0}
import { createServer } from 'node:http'
import { readFileSync } from 'node:fs'

const profiles = ['fixture-a', 'fixture-b', 'fixture-empty'].map(name => ({ name, description: '协议测试夹具，非业务数据', provider: 'mock', model: 'mock-test', tools: ['file_read'] }))
const sessions = Array.from({ length: 10 }, (_, i) => ({ sessionId: `fixture-session-${i + 1}`, profileName: 'fixture-a', channel: 'fixture', userId: 'test', status: i % 2 ? 'archived' : 'active', createdAt: '2026-11-17T00:00:00Z', lastActiveAt: '2026-11-17T01:00:00Z', messageCount: 2 }))
const server = createServer(async (request, response) => {
  console.log(`${request.method} ${request.url}`)
  let scenario = {}
  if (process.argv[2]) scenario = JSON.parse(readFileSync(process.argv[2], 'utf8').replace(/^\uFEFF/, ''))
  const send = (data, status = 200, message = 'success') => {
    response.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' })
    response.end(JSON.stringify({ code: status === 200 ? 0 : status, data, message, timestamp: Date.now() }))
  }
  if (request.method !== 'GET') return send(null, 405, 'Fixture accepts GET only')
  if (scenario.delayMs) await new Promise(resolve => setTimeout(resolve, scenario.delayMs))
  if (scenario.mode === 'error') return send(null, 503, '协议夹具：服务暂不可用，请重试')
  const empty = scenario.mode === 'empty'
  const path = new URL(request.url, 'http://127.0.0.1').pathname
  if (path === '/api/v1/profiles') return send(empty ? [] : profiles)
  if (path === '/api/v1/tools') return send(empty ? [] : [{ name: 'file_read', description: '测试工具描述（不执行）' }])
  if (path === '/api/v1/sessions') return send(empty ? [] : sessions)
  if (path === '/api/v1/sessions/stats') return send(empty ? { active: 0, archived: 0, total: 0 } : { active: 5, archived: 5, total: 10 })
  if (path === '/api/v1/info') return send({ application: 'oryxos-protocol-fixture', providers: empty ? [] : ['mock'] })
  if (path === '/api/v1/health') return send({ status: 'ok' })
  if (path.startsWith('/api/v1/sessions/fixture-session-')) return send({ sessionId: path.split('/').at(-1), profileName: 'fixture-a', messages: [
    { role: 'user', content: '只读接口测试消息 <img src=x onerror=alert(1)>' },
    { role: 'assistant', content: '协议测试回复，不是模型生成。', toolCalls: [{ id: 'call-1', name: 'file_read', argumentsJson: '{"path":"test.md"}' }] },
  ] })
  const agent = path.match(/^\/api\/v1\/agents\/(fixture-a|fixture-b|fixture-empty)\/memory$/)?.[1]
  if (agent) return send(empty || agent === 'fixture-empty' ? '' : `# ${agent} 的测试记忆\n协议夹具内容。\n<script>不能执行</script>`)
  return send(null, 404, 'Fixture route not found')
})
server.listen(8181, '127.0.0.1', () => console.log('TEST FIXTURE ONLY: http://127.0.0.1:8181'))
