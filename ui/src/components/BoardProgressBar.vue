<script setup lang="ts">
import { computed } from 'vue'

import type { BoardProgress } from '@/api/types'

const props = withDefaults(defineProps<{ progress: BoardProgress; compact?: boolean }>(), { compact: false })

const percent = computed(() =>
  props.progress.total > 0 ? Math.round((props.progress.done / props.progress.total) * 100) : 0,
)

function share(value: number | null): number {
  return props.progress.total > 0 && value ? (value / props.progress.total) * 100 : 0
}

const counts = computed(() => {
  const unit = props.progress.unit ? ` ${props.progress.unit}` : ''
  return `${props.progress.done} / ${props.progress.total}${unit}`
})
</script>

<template>
  <div class="flex min-w-0 flex-col gap-1.5">
    <div class="flex items-baseline justify-between gap-3">
      <span class="min-w-0 truncate text-content tabular-nums" :class="compact ? 'text-[12px]' : 'text-[13px] font-medium'">
        {{ counts }}
        <span v-if="progress.inProgress" class="text-muted">· {{ progress.inProgress }} in progress</span>
      </span>
      <span class="shrink-0 font-semibold text-content tabular-nums" :class="compact ? 'text-[12px]' : 'text-[15px]'">
        {{ percent }}%
      </span>
    </div>
    <div
      class="flex overflow-hidden rounded-full bg-elevated"
      :class="compact ? 'h-1.5' : 'h-2'"
      role="progressbar"
      :aria-valuenow="percent"
      aria-valuemin="0"
      aria-valuemax="100"
    >
      <div class="bg-agent-done" :style="{ width: `${share(progress.done)}%` }" />
      <div class="bg-agent-in-progress" :style="{ width: `${share(progress.inProgress)}%` }" />
    </div>
    <span v-if="progress.stage" class="truncate text-muted" :class="compact ? 'text-[11.5px]' : 'text-[12.5px]'">
      {{ progress.stage }}
    </span>
  </div>
</template>
