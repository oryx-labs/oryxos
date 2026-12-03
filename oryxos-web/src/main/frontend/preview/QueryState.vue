<script setup>
import Icon from './Icon.vue'
defineProps({ state: { type: Object, required: true }, empty: Boolean, emptyTitle: { type: String, default: '暂无内容' }, emptyText: { type: String, default: '后端暂未返回记录。' } })
defineEmits(['retry'])
</script>

<template>
  <div v-if="state.status === 'idle' || state.status === 'loading'" class="query-state" role="status">
    <Icon name="refresh" :size="22" /><p>正在读取…</p>
  </div>
  <div v-else-if="state.status === 'error'" class="query-state query-error" role="alert">
    <Icon name="warning" :size="24" /><h3>暂时无法加载</h3><p>{{ state.error }}</p>
    <button class="button" @click="$emit('retry')"><Icon name="refresh" :size="14" />重试</button>
  </div>
  <div v-else-if="empty" class="query-state">
    <Icon name="folder" :size="25" /><h3>{{ emptyTitle }}</h3><p>{{ emptyText }}</p>
  </div>
  <slot v-else />
</template>
