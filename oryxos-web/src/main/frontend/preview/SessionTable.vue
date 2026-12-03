<script setup>
import Icon from './Icon.vue'
defineProps({ sessions: { type: Array, required: true }, compact: Boolean })
defineEmits(['select'])
const statusLabel = value => ({ active: '活跃', archived: '已归档' }[value] || value || '未提供')
function formatDate(value) {
  if (!value) return '未提供'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString('zh-CN', { hour12: false })
}
</script>

<template>
  <div class="table-scroll"><table :class="['session-table', compact ? 'overview-table' : 'full-table']">
    <thead><tr><th>会话</th><th>状态</th><th v-if="!compact">消息数</th><th>最近活动</th><th></th></tr></thead>
    <tbody><tr v-for="session in sessions" :key="session.sessionId" @click="$emit('select', session)">
      <td><button class="table-title" @click.stop="$emit('select', session)"><span class="row-icon"><Icon name="chat" :size="17" /></span><span><strong>{{ session.profileName }} 的会话</strong><small class="mono">{{ session.sessionId }}</small><small v-if="!compact">{{ session.channel || '未提供渠道' }}</small></span></button></td>
      <td><span :class="['status', `session-${session.status}`]"><span></span>{{ statusLabel(session.status) }}</span></td>
      <td v-if="!compact" class="mono subtle">{{ session.messageCount }}</td>
      <td class="subtle nowrap">{{ formatDate(session.lastActiveAt) }}</td><td><Icon name="chevron" :size="14" class="row-chevron" /></td>
    </tr></tbody>
  </table></div>
</template>
