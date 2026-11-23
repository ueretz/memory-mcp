<script setup lang="ts">
import { computed } from 'vue'

import type { BoardState } from '@/api/types'
import { STATE_META } from '@/lib/projectBoard'

const props = withDefaults(defineProps<{ state: BoardState; size?: 'sm' | 'md' }>(), { size: 'md' })

const meta = computed(() => STATE_META[props.state])
</script>

<template>
  <span
    class="inline-flex shrink-0 items-center gap-1.5 rounded-full font-medium whitespace-nowrap"
    :class="[meta.soft, meta.text, size === 'sm' ? 'px-1.5 py-0.5 text-[10.5px]' : 'px-2 py-0.5 text-[11.5px]']"
  >
    <span class="size-1.5 rounded-full" :class="meta.fill" />
    {{ meta.label }}
  </span>
</template>
