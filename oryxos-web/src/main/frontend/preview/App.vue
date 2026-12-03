<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import Icon from './Icon.vue'
import QueryState from './QueryState.vue'
import SessionTable from './SessionTable.vue'
import { createReadOnlyApi } from './api.js'
import { createReadResource } from './resource.js'
import logo from '../src/assets/logo.svg'

const nav = [
  { id: 'overview', label: '工作空间概览', short: '概览', icon: 'overview' },
  { id: 'sessions', label: '会话记录', short: '会话', icon: 'chat' },
  { id: 'agents', label: 'Agent 工作区', short: 'Agent', icon: 'agent' },
  { id: 'tools', label: '工具库', short: '工具', icon: 'tool' },
  { id: 'memory', label: '长期记忆', short: '记忆', icon: 'memory' },
  { id: 'system', label: '模型与运行状态', short: '运行状态', icon: 'server' },
]
const headings = {
  overview: ['让每一次任务，有迹可循。', '查看当前服务的 Agent、会话与工具，了解已经积累的上下文。'],
  sessions: ['每一次对话，都有上下文。', '查看最近 100 个会话；活跃与归档表示会话状态，不代表任务执行结果。'],
  agents: ['让合适的 Agent，处理合适的事。', '查看已加载的 Profile、模型配置和绑定工具。'],
  tools: ['把模型的判断，连接到行动。', '浏览服务已注册的工具及其用途。'],
  memory: ['把值得记住的，留下来。', '按 Agent 查看服务返回的长期记忆上下文。'],
  system: ['一个入口，连接模型能力。', '查看服务可访问性，以及已加载 Profile 引用的 Provider。'],
}
const api = createReadOnlyApi()
const resources = Object.fromEntries(['profiles', 'sessions', 'sessionStats', 'tools', 'info', 'health'].map(key => [key, createReadResource()]))
const memory = createReadResource()
const detail = createReadResource()
const pageResources = {
  overview: ['profiles', 'sessions', 'sessionStats', 'tools', 'info', 'health'],
  sessions: ['sessions'], agents: ['profiles'], tools: ['tools'], memory: ['profiles'], system: ['info', 'health', 'profiles'],
}
const active = ref('overview')
const mobileNav = ref(false)
const query = ref('')
const filter = ref('all')
const page = ref(1)
const dialog = ref(null)
const dialogEl = ref(null)
const globalSearch = ref('')
const memoryAgent = ref('')
const toast = ref('')
let toastTimer
let previousFocus
let pageGeneration = 0
let disposed = false
const current = computed(() => nav.find(item => item.id === active.value))
const agents = computed(() => resources.profiles.state.data || [])
const sessions = computed(() => resources.sessions.state.data || [])
const tools = computed(() => resources.tools.state.data || [])
const providers = computed(() => resources.info.state.data?.providers || [])
const matches = (...values) => values.join(' ').toLowerCase().includes(query.value.toLowerCase())
const filteredSessions = computed(() => sessions.value.filter(row => (filter.value === 'all' || row.status === filter.value) && matches(row.sessionId, row.profileName, row.channel)))
const sessionPage = computed(() => filteredSessions.value.slice((page.value - 1) * 8, page.value * 8))
const filteredAgents = computed(() => agents.value.filter(row => matches(row.name, row.description, row.provider, row.model)))
const filteredTools = computed(() => tools.value.filter(row => matches(row.name, row.description)))
const searchResults = computed(() => [
  ...nav.map(item => ({ ...item, kind: 'nav', subtitle: '工作空间页面' })),
  ...agents.value.map(item => ({ ...item, id: item.name, label: item.name, icon: 'agent', kind: 'agent', subtitle: item.model || '已加载的 Agent' })),
].filter(item => `${item.label} ${item.subtitle}`.toLowerCase().includes(globalSearch.value.toLowerCase())))
const metrics = computed(() => [
  { label: '已加载 Agent', value: agents.value.length, unit: '个', icon: 'agent', resource: 'profiles', caption: '当前 Profile 配置' },
  { label: '会话总数', value: resources.sessionStats.state.data?.total, unit: '个', icon: 'chat', resource: 'sessionStats', caption: '服务返回的全部会话统计' },
  { label: '已注册工具', value: tools.value.length, unit: '项', icon: 'tool', resource: 'tools', caption: '当前工具注册表' },
  { label: '已配置 Provider', value: providers.value.length, unit: '个', icon: 'server', resource: 'info', caption: 'Profile 引用，未作连通测试' },
])
const lastRead = computed(() => {
  const dates = [...Object.values(resources), memory, detail].map(resource => resource.state.loadedAt).filter(Boolean)
  return dates.length ? formatDate(new Date(Math.max(...dates.map(date => date.getTime())))) : '尚无成功读取'
})
const busy = computed(() => pageResources[active.value].some(key => resources[key].state.status === 'loading') || (active.value === 'memory' && memory.state.status === 'loading'))
const formatDate = value => {
  if (!value) return '未提供'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString('zh-CN', { hour12: false })
}
const providerModels = name => [...new Set(agents.value.filter(agent => agent.provider === name).map(agent => agent.model).filter(Boolean))].join('、') || '未提供'
const roleLabel = role => ({ user: '用户', assistant: 'Agent', system: '系统', tool: '工具' }[role] || role)
function load(key) { return resources[key].load(signal => api[key](signal)) }
async function loadPage(force = false) {
  const generation = ++pageGeneration
  const id = active.value
  if (id === 'memory' && force) memory.cancel()
  await Promise.all(pageResources[id].map(key => {
    const status = resources[key].state.status
    return force || status !== 'ready' ? load(key) : Promise.resolve()
  }))
  if (disposed || generation !== pageGeneration || active.value !== id) return
  if (id === 'memory' && resources.profiles.state.status === 'ready') {
    const name = agents.value.some(agent => agent.name === memoryAgent.value) ? memoryAgent.value : agents.value[0]?.name
    if (name) selectMemory(name)
    else { memory.cancel(); memoryAgent.value = '' }
  }
}
function navigate(id) {
  if (!nav.some(item => item.id === id)) return
  memory.cancel()
  active.value = id
  query.value = ''
  filter.value = 'all'
  page.value = 1
  mobileNav.value = false
  window.location.hash = id
  loadPage()
}
function refresh() { page.value = 1; return loadPage(true) }
function selectMemory(name) {
  memoryAgent.value = name
  return memory.load(signal => api.memory(name, signal))
}
function notify(message) {
  toast.value = message
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => { toast.value = '' }, 3200)
}
async function open(type, data = null) {
  if (!dialogEl.value.open) previousFocus = document.activeElement
  detail.cancel()
  dialog.value = { type, data }
  globalSearch.value = ''
  if (type === 'session') loadDetail()
  await nextTick()
  if (disposed || !dialog.value) return
  if (!dialogEl.value.open) dialogEl.value.showModal()
  dialogEl.value.querySelector('[autofocus]')?.focus()
}
function loadDetail() {
  const id = dialog.value?.data?.sessionId
  if (id) return detail.load(signal => api.session(id, signal))
}
function close() {
  detail.cancel()
  dialogEl.value?.close()
  dialog.value = null
  if (previousFocus?.isConnected) previousFocus.focus()
}
function chooseSearch(result) {
  if (result.kind === 'agent') open('agent', result)
  else { close(); navigate(result.id) }
}
function viewMemory(name) { memoryAgent.value = name; close(); navigate('memory') }
async function copy(value) {
  try { await navigator.clipboard.writeText(value); notify('已复制') }
  catch { notify('浏览器未允许复制，可手动选择文本') }
}
function keydown(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') { event.preventDefault(); open('search') }
  if (event.key === 'Escape') mobileNav.value = false
}
function onHashChange() {
  const id = window.location.hash.slice(1)
  if (nav.some(item => item.id === id) && id !== active.value) navigate(id)
}
onMounted(() => {
  const id = window.location.hash.slice(1)
  if (nav.some(item => item.id === id)) active.value = id
  loadPage()
  document.addEventListener('keydown', keydown)
  window.addEventListener('hashchange', onHashChange)
})
onBeforeUnmount(() => {
  disposed = true
  pageGeneration++
  Object.values(resources).forEach(resource => resource.cancel())
  memory.cancel(); detail.cancel()
  clearTimeout(toastTimer)
  document.removeEventListener('keydown', keydown)
  window.removeEventListener('hashchange', onHashChange)
})
</script>

<template>
  <div class="app-shell">
    <button v-if="mobileNav" class="sidebar-scrim" aria-label="关闭导航" @click="mobileNav = false"></button>
    <aside class="sidebar" :class="{ expanded: mobileNav }">
      <a href="#overview" class="brand" aria-label="OryxOS 概览" @click.prevent="navigate('overview')"><img :src="logo" alt="OryxOS" /><span class="brand-edition">CONSOLE</span></a>
      <div class="workspace-switch"><span class="workspace-icon"><Icon name="folder" :size="17" /></span><span><strong>当前服务</strong><small>Read-only workspace</small></span></div>
      <div class="nav-caption">工作空间</div>
      <nav aria-label="主导航">
        <button v-for="item in nav.slice(0, 5)" :key="item.id" :class="['nav-item', { active: active === item.id }]" :aria-current="active === item.id ? 'page' : undefined" @click="navigate(item.id)"><Icon :name="item.icon" /><span>{{ item.label }}</span><span v-if="item.id === 'agents' && resources.profiles.state.status === 'ready'" class="nav-count">{{ agents.length }}</span></button>
        <div class="nav-caption system-caption">系统</div>
        <button :class="['nav-item', { active: active === 'system' }]" :aria-current="active === 'system' ? 'page' : undefined" @click="navigate('system')"><Icon name="server" /><span>模型与运行状态</span></button>
      </nav>
      <div class="sidebar-bottom"><div class="sidebar-note"><div class="orbit-mark"><Icon name="spark" :size="22" /></div><strong>专注任务，保持掌控。</strong><p>查看模型配置、会话记录<br />与 Agent 的长期记忆。</p><button @click="open('help')">了解这个工作空间 <Icon name="arrow" :size="14" /></button></div><button class="help-link" @click="open('help')"><Icon name="memory" :size="16" /> 使用指南 <Icon name="arrow" :size="14" /></button><div class="sidebar-version"><span>OryxOS</span><span class="mono">READ ONLY</span></div></div>
    </aside>
    <div class="main-shell">
      <header class="topbar"><div class="breadcrumb"><button class="icon-button mobile-menu" aria-label="打开导航" @click="mobileNav = true"><Icon name="menu" /></button><span>工作空间</span><span class="crumb-slash">/</span><strong>{{ current.short }}</strong></div><div class="top-actions"><button class="search-trigger" aria-label="搜索工作空间" @click="open('search')"><Icon name="search" :size="15" /><span>搜索工作空间</span><kbd>Ctrl K</kbd></button><span class="demo-badge"><span class="tiny-dot orange"></span>只读模式</span></div></header>
      <main id="main-content" class="page">
        <section class="page-heading"><div><div class="eyebrow"><span></span>{{ active === 'overview' ? 'YOUR AGENT WORKSPACE' : current.label }}</div><h1>{{ headings[active][0] }}</h1><p>{{ headings[active][1] }}</p></div><button class="button" :disabled="busy" @click="refresh"><Icon name="refresh" :size="15" />{{ busy ? '正在读取' : '刷新数据' }}</button></section>

        <template v-if="active === 'overview'">
          <div class="metric-grid"><article v-for="metric in metrics" :key="metric.label" class="metric panel"><div class="metric-label">{{ metric.label }}<Icon :name="metric.icon" :size="17" /></div><QueryState :state="resources[metric.resource].state" @retry="load(metric.resource)"><div class="metric-value">{{ metric.value }}<span>{{ metric.unit }}</span></div><div class="metric-bottom"><span>{{ metric.caption }}</span></div></QueryState></article></div>
          <div class="overview-grid">
            <section class="panel recent-panel"><div class="panel-heading"><div><h2>最近会话</h2><p>按最近活动排序</p></div><button class="text-button" @click="navigate('sessions')">查看全部<Icon name="arrow" :size="15" /></button></div><QueryState :state="resources.sessions.state" :empty="!sessions.length" empty-title="暂无会话" @retry="load('sessions')"><SessionTable :sessions="sessions.slice(0, 5)" compact @select="open('session', $event)" /></QueryState><div class="table-foot"><Icon name="info" :size="14" /><span>会话详情最多展示最近 100 条消息</span></div></section>
            <section class="panel provider-panel"><div class="panel-heading"><h2>Provider 配置</h2><span class="tag">未探测连通性</span></div><QueryState :state="resources.info.state" :empty="!providers.length" empty-title="暂无 Provider 引用" @retry="load('info')"><div v-for="provider in providers" :key="provider" class="live-provider"><span class="provider-symbol"><Icon name="server" :size="22" /></span><div><h3 class="mono">{{ provider }}</h3><span class="subtle">已被 Profile 引用</span></div></div></QueryState><p class="provider-note">已配置表示存在引用，不代表模型已经连接成功。</p><button class="provider-link" @click="navigate('system')">查看运行状态<Icon name="arrow" :size="15" /></button></section>
          </div>
          <section class="agent-overview"><div class="section-heading"><div><h2>你的 Agent</h2><p>已加载的 Profile</p></div><button class="text-button" @click="navigate('agents')">查看全部<Icon name="arrow" :size="15" /></button></div><QueryState :state="resources.profiles.state" :empty="!agents.length" empty-title="暂无 Agent" @retry="load('profiles')"><div class="agent-grid"><button v-for="agent in agents.slice(0, 3)" :key="agent.name" class="agent-card panel" @click="open('agent', agent)"><div class="agent-card-top"><span class="agent-symbol"><Icon name="agent" :size="22" /></span><span class="agent-role mono">{{ agent.provider || '未提供 Provider' }}</span><Icon name="arrow" :size="17" class="agent-arrow" /></div><h3>{{ agent.name }}</h3><p>{{ agent.description || '暂无描述' }}</p><div class="agent-card-bottom"><span>已加载</span><span>{{ agent.tools.length }} 个工具<span class="dot-divider">·</span><span class="mono">{{ agent.model || '未提供模型' }}</span></span></div></button></div></QueryState></section>
        </template>

        <section v-else-if="active === 'sessions'" class="panel">
          <div class="list-toolbar"><div class="tabs" aria-label="会话状态筛选"><button v-for="option in [{ id: 'all', label: '全部会话' }, { id: 'active', label: '活跃' }, { id: 'archived', label: '已归档' }]" :key="option.id" :class="{ selected: filter === option.id }" :aria-pressed="filter === option.id" @click="filter = option.id; page = 1">{{ option.label }}</button></div><label class="search-field"><Icon name="search" :size="16" /><input v-model="query" placeholder="搜索编号、Agent 或渠道" aria-label="搜索会话" @input="page = 1" /></label></div>
          <QueryState :state="resources.sessions.state" :empty="!sessions.length" empty-title="暂无会话" @retry="load('sessions')"><div v-if="!filteredSessions.length" class="inline-empty"><h3>没有匹配的会话</h3><button class="text-button" @click="query = ''; filter = 'all'; page = 1">清除筛选</button></div><SessionTable v-else :sessions="sessionPage" @select="open('session', $event)" /><div class="pagination"><span>本次返回 {{ sessions.length }} 条 · 筛选后 {{ filteredSessions.length }} 条</span><div><button class="icon-button" aria-label="上一页" :disabled="page <= 1" @click="page--"><Icon name="chevron" class="rotate" :size="16" /></button><span class="mono">{{ page }} / {{ Math.max(1, Math.ceil(filteredSessions.length / 8)) }}</span><button class="icon-button" aria-label="下一页" :disabled="page * 8 >= filteredSessions.length" @click="page++"><Icon name="chevron" :size="16" /></button></div></div></QueryState>
        </section>

        <template v-else-if="active === 'agents'">
          <div class="standalone-toolbar"><div class="section-note">Agent 配置目录</div><label class="search-field"><Icon name="search" :size="16" /><input v-model="query" placeholder="搜索 Agent 或模型" aria-label="搜索 Agent" /></label></div><QueryState :state="resources.profiles.state" :empty="!agents.length" empty-title="暂无 Agent" @retry="load('profiles')"><div v-if="!filteredAgents.length" class="panel inline-empty"><h3>没有匹配的 Agent</h3><button class="text-button" @click="query = ''">清除搜索</button></div><div class="agent-grid expanded-grid"><button v-for="agent in filteredAgents" :key="agent.name" class="agent-card panel" @click="open('agent', agent)"><div class="agent-card-top"><span class="agent-symbol"><Icon name="agent" :size="24" /></span><span class="agent-role mono">{{ agent.provider || '未提供 Provider' }}</span><Icon name="arrow" :size="17" class="agent-arrow" /></div><h3>{{ agent.name }}</h3><p>{{ agent.description || '暂无描述' }}</p><div class="tag-row"><span v-for="tool in agent.tools.slice(0, 3)" :key="tool" class="tag mono">{{ tool }}</span></div><div class="agent-card-bottom"><span>已加载</span><span>{{ agent.tools.length }} 个工具<span class="dot-divider">·</span>{{ agent.model || '未提供模型' }}</span></div></button></div></QueryState>
        </template>

        <section v-else-if="active === 'tools'" class="panel">
          <div class="list-toolbar tools-toolbar"><h2>已注册工具</h2><label class="search-field"><Icon name="search" :size="16" /><input v-model="query" placeholder="搜索工具名称或描述" aria-label="搜索工具" /></label></div><QueryState :state="resources.tools.state" :empty="!tools.length" empty-title="暂无工具" @retry="load('tools')"><div v-if="!filteredTools.length" class="inline-empty"><h3>没有匹配的工具</h3><button class="text-button" @click="query = ''">清除搜索</button></div><div class="tool-list"><button v-for="tool in filteredTools" :key="tool.name" class="tool-row" @click="open('tool', tool)"><span class="row-icon"><Icon name="tool" :size="21" /></span><span class="tool-title"><strong class="mono">{{ tool.name }}</strong><small>{{ tool.description || '暂无描述' }}</small></span><Icon name="chevron" :size="16" /></button></div></QueryState><div class="table-foot"><Icon name="info" :size="14" />此页展示工具目录，不执行工具。</div>
        </section>

        <template v-else-if="active === 'memory'">
          <QueryState :state="resources.profiles.state" :empty="!agents.length" empty-title="暂无可查看记忆的 Agent" @retry="loadPage(true)"><div class="memory-layout"><aside class="panel memory-nav"><div class="panel-heading"><h2>Agent 记忆</h2><span class="count-badge">{{ agents.length }}</span></div><button v-for="agent in agents" :key="agent.name" :class="{ selected: memoryAgent === agent.name }" :aria-pressed="memoryAgent === agent.name" @click="selectMemory(agent.name)"><Icon name="agent" :size="18" /><span>{{ agent.name }}</span><Icon name="chevron" :size="14" /></button></aside><section class="panel memory-document"><div class="document-header"><Icon name="memory" :size="17" /><span>{{ memoryAgent }} · 长期记忆上下文</span><span class="tag">只读</span></div><QueryState :state="memory.state" :empty="!memory.state.data?.trim()" empty-title="这个 Agent 暂无长期记忆" empty-text="后端返回的记忆内容为空。" @retry="selectMemory(memoryAgent)"><article><div class="document-meta">读取于 {{ formatDate(memory.state.loadedAt) }}</div><pre class="memory-text">{{ memory.state.data }}</pre></article></QueryState></section></div></QueryState>
        </template>

        <template v-else-if="active === 'system'">
          <section class="panel system-health"><QueryState :state="resources.health.state" @retry="load('health')"><div class="system-banner"><span class="state-symbol"><Icon name="server" :size="26" /></span><div><h2>{{ resources.health.state.data?.status === 'ok' ? '服务可访问' : '服务返回状态' }}</h2><p>这是 HTTP 服务健康检查，不包含模型推理测试。</p></div><span :class="['status', resources.health.state.data?.status === 'ok' ? 'success' : 'neutral']"><span></span>{{ resources.health.state.data?.status }}</span></div></QueryState></section>
          <div class="system-grid"><section class="panel"><div class="panel-heading"><h2>Provider 信息</h2><span class="tag">配置</span></div><QueryState :state="resources.info.state" :empty="!providers.length" empty-title="暂无 Provider 引用" @retry="load('info')"><div v-for="provider in providers" :key="provider" class="provider-entry"><div class="live-provider"><span class="provider-symbol"><Icon name="spark" :size="24" /></span><h3 class="mono">{{ provider }}</h3></div><QueryState :state="resources.profiles.state" @retry="load('profiles')"><dl class="details-list"><div><dt>模型配置</dt><dd class="mono">{{ providerModels(provider) }}</dd></div><div><dt>引用的 Agent</dt><dd>{{ agents.filter(agent => agent.provider === provider).length }} 个</dd></div></dl></QueryState></div></QueryState><p class="provider-note">这里只显示配置引用；模型是否可用需要单独验证。</p></section><section class="panel"><div class="panel-heading"><h2>服务信息</h2></div><QueryState :state="resources.info.state" @retry="load('info')"><dl class="details-list"><div><dt>应用</dt><dd class="mono">{{ resources.info.state.data?.application }}</dd></div><div><dt>读取时间</dt><dd>{{ formatDate(resources.info.state.loadedAt) }}</dd></div></dl></QueryState><dl class="details-list"><div><dt>页面模式</dt><dd>只读查询</dd></div><div><dt>会话详情</dt><dd>最多最近 100 条消息</dd></div></dl></section></div>
        </template>
        <footer class="page-footer"><span>OryxOS<span class="dot-divider">/</span>让 Agent 有序工作</span><span>最近读取：{{ lastRead }}</span></footer>
      </main>
    </div>

    <dialog ref="dialogEl" :class="['dialog', { drawer: ['session', 'agent', 'tool'].includes(dialog?.type), 'search-dialog': dialog?.type === 'search' }]" aria-labelledby="dialog-title" @cancel.prevent="close" @click="event => { if (event.target === dialogEl) close() }">
      <template v-if="dialog"><div class="dialog-header"><div><div class="eyebrow">ORYXOS WORKSPACE</div><h2 id="dialog-title">{{ { session: '会话详情', agent: 'Agent 详情', tool: '工具详情', help: '从这里开始', search: '搜索工作空间' }[dialog.type] }}</h2></div><button class="icon-button" aria-label="关闭对话框" @click="close"><Icon name="close" :size="20" /></button></div>
        <div v-if="dialog.type === 'session'" class="dialog-body"><div class="detail-meta"><code>{{ dialog.data.sessionId }}</code><button class="icon-button small" aria-label="复制会话编号" @click="copy(dialog.data.sessionId)"><Icon name="copy" :size="14" /></button></div><p class="dialog-description">{{ dialog.data.profileName }} · 最多最近 100 条消息</p><QueryState :state="detail.state" :empty="!detail.state.data?.messages.length" empty-title="此会话暂无消息" @retry="loadDetail"><article v-for="(message, index) in detail.state.data?.messages" :key="index" class="message"><strong>{{ roleLabel(message.role) }}<span v-if="message.toolName" class="mono">{{ message.toolName }}</span></strong><pre v-if="message.content" class="message-content">{{ message.content }}</pre><p v-else class="subtle">无文本内容</p><div v-for="(call, callIndex) in message.toolCalls || []" :key="call.id || callIndex" class="tool-call"><strong class="mono">{{ call.name }}</strong><pre class="message-content">{{ call.argumentsJson }}</pre></div><p v-if="message.media?.length" class="subtle">包含 {{ message.media.length }} 个媒体附件</p></article></QueryState></div>
        <div v-else-if="dialog.type === 'agent'" class="dialog-body"><div class="detail-title"><h3>{{ dialog.data.name }}</h3><span class="status neutral">已加载</span></div><p class="dialog-description">{{ dialog.data.description || '暂无描述' }}</p><dl class="details-list"><div><dt>Provider</dt><dd class="mono">{{ dialog.data.provider || '未提供' }}</dd></div><div><dt>模型</dt><dd class="mono">{{ dialog.data.model || '未提供' }}</dd></div></dl><h3>绑定工具</h3><div class="tag-row"><span v-for="tool in dialog.data.tools" :key="tool" class="tag mono">{{ tool }}</span><span v-if="!dialog.data.tools.length" class="subtle">未绑定工具</span></div><div class="dialog-actions"><button class="button" @click="viewMemory(dialog.data.name)"><Icon name="memory" :size="16" />查看长期记忆</button></div></div>
        <div v-else-if="dialog.type === 'tool'" class="dialog-body"><h3 class="mono">{{ dialog.data.name }}</h3><p class="dialog-description preserve-text">{{ dialog.data.description || '暂无描述' }}</p><div class="notice"><Icon name="info" :size="17" /><p>当前目录接口只提供名称与描述。</p></div></div>
        <div v-else-if="dialog.type === 'search'" class="dialog-body"><label class="global-search-field"><Icon name="search" /><input v-model="globalSearch" autofocus placeholder="搜索页面或已加载的 Agent" aria-label="全局搜索" /></label><div class="search-results"><button v-for="result in searchResults" :key="`${result.kind}-${result.id}`" @click="chooseSearch(result)"><Icon :name="result.icon" :size="19" /><span><strong>{{ result.label }}</strong><small>{{ result.subtitle }}</small></span><Icon name="arrow" :size="15" /></button><div v-if="!searchResults.length" class="inline-empty">没有找到相关内容</div></div></div>
        <div v-else class="dialog-body"><p class="dialog-description">在这里查看会话、Agent、工具、长期记忆与服务状态。数据由当前连接的 OryxOS 服务提供，点击“刷新数据”读取最新内容。</p><div class="notice"><Icon name="info" :size="17" /><p>会话“活跃”是会话状态；Provider“已配置”是配置状态。它们不代表任务正在运行或模型连接成功。</p></div></div>
      </template>
    </dialog>
    <Transition name="toast"><div v-if="toast" class="toast-message" role="status"><Icon name="check" :size="16" />{{ toast }}</div></Transition>
  </div>
</template>
