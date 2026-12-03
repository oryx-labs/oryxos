export class ApiError extends Error {
  constructor(message, status = 0) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

const invalid = () => new ApiError('服务返回的数据格式不符合约定，请检查后端版本。')
const isObject = value => value !== null && typeof value === 'object' && !Array.isArray(value)
const isText = value => typeof value === 'string'
const optionalText = value => value == null || isText(value)
const isCount = value => Number.isInteger(value) && value >= 0
const optionalList = (value, validItem) => value == null || (Array.isArray(value) && value.every(validItem))
const validMessage = message => isObject(message) && isText(message.role) && optionalText(message.content)
  && optionalText(message.toolName) && optionalText(message.toolCallId)
  && optionalList(message.toolCalls, call => isObject(call) && isText(call.name) && optionalText(call.id) && optionalText(call.argumentsJson))
  && optionalList(message.media, media => isObject(media) && isText(media.uri) && optionalText(media.mimeType))
function segment(value) {
  if (!isText(value) || !value.trim() || value === '.' || value === '..') throw new ApiError('缺少有效的查询标识。')
  return encodeURIComponent(value)
}
function list(value, validItem) {
  if (!Array.isArray(value) || !value.every(validItem)) throw invalid()
  return value
}

/** Fixed read-only surface: no generic request or mutation method is exported. */
export function createReadOnlyApi({ fetchImpl = globalThis.fetch, timeoutMs = 12000 } = {}) {
  async function read(path, signal) {
    const controller = new AbortController()
    const abort = () => controller.abort()
    let timedOut = false
    if (signal?.aborted) abort()
    else signal?.addEventListener('abort', abort, { once: true })
    const timer = setTimeout(() => { timedOut = true; controller.abort() }, timeoutMs)
    try {
      const response = await fetchImpl(`/api/v1${path}`, {
        method: 'GET', credentials: 'same-origin', cache: 'no-store',
        headers: { Accept: 'application/json' }, signal: controller.signal,
      })
      const contentType = response.headers.get('content-type') || ''
      if (!contentType.toLowerCase().includes('application/json')) {
        const message = response.status === 401 ? '服务需要登录，请在已有管理台完成登录后重试。'
          : response.status === 403 ? '当前身份没有查看此内容的权限。'
            : response.ok ? '没有收到 API 数据，请检查服务地址和 /api/v1 代理配置。'
              : `服务暂时无法响应（HTTP ${response.status}），请检查后端是否已启动。`
        throw new ApiError(message, response.status)
      }
      const envelope = await response.json()
      if (!response.ok || (isObject(envelope) && Number.isInteger(envelope.code) && envelope.code !== 0)) {
        const message = isText(envelope?.message) && envelope.message.trim()
          ? envelope.message.slice(0, 600) : `请求失败（HTTP ${response.status}）。`
        throw new ApiError(message, response.status)
      }
      if (!isObject(envelope) || envelope.code !== 0 || !Object.hasOwn(envelope, 'data')) throw invalid()
      return envelope.data
    } catch (error) {
      if (signal?.aborted) throw new DOMException('查询已取消', 'AbortError')
      if (timedOut) throw new ApiError('查询超时，请检查服务状态后重试。')
      if (error instanceof ApiError) throw error
      if (error instanceof SyntaxError) throw invalid()
      throw new ApiError('无法连接服务，请确认后端已启动并检查接口代理。')
    } finally {
      clearTimeout(timer)
      signal?.removeEventListener('abort', abort)
    }
  }

  return Object.freeze({
    async profiles(signal) {
      return list(await read('/profiles', signal), item => isObject(item) && isText(item.name)
        && ['description', 'provider', 'model'].every(key => optionalText(item[key]))
        && Array.isArray(item.tools) && item.tools.every(isText))
    },
    async tools(signal) {
      return list(await read('/tools', signal), item => isObject(item) && isText(item.name) && optionalText(item.description))
    },
    async sessions(signal) {
      return list(await read('/sessions', signal), item => isObject(item) && isText(item.sessionId)
        && isText(item.profileName) && isCount(item.messageCount)
        && ['status', 'channel', 'createdAt', 'lastActiveAt'].every(key => optionalText(item[key])))
    },
    async session(id, signal) {
      const data = await read(`/sessions/${segment(id)}`, signal)
      if (!isObject(data) || !isText(data.sessionId) || !Array.isArray(data.messages)
        || !data.messages.every(validMessage)) throw invalid()
      return data
    },
    async sessionStats(signal) {
      const data = await read('/sessions/stats', signal)
      if (!isObject(data) || !['active', 'archived', 'total'].every(key => isCount(data[key]))) throw invalid()
      return data
    },
    async memory(name, signal) {
      const data = await read(`/agents/${segment(name)}/memory`, signal)
      if (!isText(data)) throw invalid()
      return data
    },
    async info(signal) {
      const data = await read('/info', signal)
      if (!isObject(data) || !isText(data.application) || !Array.isArray(data.providers)
        || !data.providers.every(isText)) throw invalid()
      return data
    },
    async health(signal) {
      const data = await read('/health', signal)
      if (!isObject(data) || !isText(data.status)) throw invalid()
      return data
    },
  })
}
