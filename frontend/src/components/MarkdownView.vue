<script setup lang="ts">
import { computed } from 'vue'
import { renderMarkdown } from '@/utils/markdown'

const props = defineProps<{ content?: string | null }>()
const html = computed(() => renderMarkdown(props.content))
</script>

<template>
  <div v-if="content" class="markdown-body" v-html="html"></div>
  <div v-else class="muted" style="font-size: 13.5px">暂无内容</div>
</template>
