import test from 'node:test'
import assert from 'node:assert/strict'
import { createReadResource } from '../resource.js'

function deferred() { let resolve, reject; const promise = new Promise((ok, fail) => { resolve = ok; reject = fail }); return { promise, resolve, reject } }

test('switching Agent or session aborts the previous request and ignores its late data', async () => {
  const resource = createReadResource()
  const first = deferred(), second = deferred()
  let oldSignal
  const oldLoad = resource.load(signal => { oldSignal = signal; return first.promise })
  const newLoad = resource.load(() => second.promise)
  assert.equal(oldSignal.aborted, true)
  second.resolve('Agent B'); await newLoad
  first.resolve('Agent A'); await oldLoad
  assert.equal(resource.state.data, 'Agent B')
  assert.equal(resource.state.status, 'ready')
})

test('a stale failure cannot replace a more recent success', async () => {
  const resource = createReadResource(), first = deferred()
  const oldLoad = resource.load(() => first.promise)
  await resource.load(async () => 'new')
  first.reject(new Error('late error')); await oldLoad
  assert.equal(resource.state.data, 'new'); assert.equal(resource.state.error, '')
})

test('closing a detail or unmounting prevents late result mutations', async () => {
  const resource = createReadResource(), pending = deferred()
  let signal
  const request = resource.load(s => { signal = s; return pending.promise })
  resource.cancel()
  assert.equal(signal.aborted, true)
  pending.resolve('late detail'); await request
  assert.equal(resource.state.status, 'idle'); assert.equal(resource.state.data, null); assert.equal(resource.state.loadedAt, null)
})

test('failure clears previous data and retry recovers to a real empty result', async () => {
  const resource = createReadResource()
  await resource.load(async () => ['old'])
  await resource.load(async () => { throw new Error('backend offline') })
  assert.equal(resource.state.status, 'error'); assert.equal(resource.state.data, null); assert.equal(resource.state.error, 'backend offline')
  await resource.load(async () => [])
  assert.equal(resource.state.status, 'ready'); assert.deepEqual(resource.state.data, []); assert.equal(resource.state.error, '')
  assert.ok(resource.state.loadedAt instanceof Date)
})
