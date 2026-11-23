<script setup lang="ts">
import { computed } from 'vue'

import type { BoardSummary } from '@/api/types'
import { percent, summaryCounts } from '@/lib/projectBoard'

import BoardStackedBar from './BoardStackedBar.vue'

/** Compact board progress for the project card: counts, percent, stacked bar, current stage. */
const props = defineProps<{ summary: BoardSummary }>()

const done = computed(() => percent(props.summary.doneTasks, props.summary.totalTasks))
</script>

<template>
  <div class="flex min-w-0 flex-col gap-1.5">
    <div class="flex items-baseline justify-between gap-3 text-[12px]">
      <span class="min-w-0 truncate text-content tabular-nums">
        {{ summary.doneTasks }} / {{ summary.totalTasks }} задач
        <span v-if="summary.inProgressTasks" class="text-muted">· {{ summary.inProgressTasks }} в работе</span>
      </span>
      <span class="shrink-0 font-semibold text-content tabular-nums">{{ done }}%</span>
    </div>
    <BoardStackedBar :counts="summaryCounts(summary)" :total="summary.totalTasks" :height="6" />
    <span v-if="summary.currentStage" class="truncate text-[11.5px] text-muted">{{ summary.currentStage }}</span>
  </div>
</template>
