import { reactive } from 'vue'

/** A view owns its resource; cancellation also invalidates non-cooperative responses. */
export function createReadResource() {
  const state = reactive({ status: 'idle', data: null, error: '', loadedAt: null })
  let generation = 0
  let controller
  function cancel() {
    generation++
    controller?.abort()
    controller = undefined
    if (state.status === 'loading') state.status = 'idle'
  }
  async function load(reader) {
    cancel()
    const current = generation
    controller = new AbortController()
    const signal = controller.signal
    Object.assign(state, { status: 'loading', data: null, error: '', loadedAt: null })
    try {
      const data = await reader(signal)
      if (current !== generation) return
      Object.assign(state, { status: 'ready', data, loadedAt: new Date() })
    } catch (error) {
      if (current !== generation) return
      if (error.name === 'AbortError') state.status = 'idle'
      else Object.assign(state, { status: 'error', error: error.message || '查询失败，请重试。' })
    } finally {
      if (current === generation) controller = undefined
    }
  }
  return { state, load, cancel }
}
