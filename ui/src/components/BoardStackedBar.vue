<script setup lang="ts">
import { computed } from 'vue'

import type { BoardState } from '@/api/types'
import { segments } from '@/lib/projectBoard'

/** Progress bar split by task state, with a 2px surface gap between segments. */
const props = withDefaults(
  defineProps<{ counts: Record<BoardState, number>; total: number; height?: number }>(),
  { height: 8 },
)

const parts = computed(() => segments(props.counts, props.total))
</script>

<template>
  <div
    class="flex w-full gap-[2px] overflow-hidden rounded-full bg-elevated"
    :style="{ height: `${height}px` }"
    role="img"
    :aria-label="parts.map((part) => `${part.meta.label}: ${part.count}`).join(', ')"
  >
    <div
      v-for="part in parts"
      :key="part.meta.state"
      class="h-full first:rounded-l-full last:rounded-r-full"
      :class="part.meta.fill"
      :style="{ width: `${part.percent}%` }"
      :title="`${part.meta.label}: ${part.count}`"
    />
  </div>
</template>
