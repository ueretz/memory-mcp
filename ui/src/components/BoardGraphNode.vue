<script setup lang="ts">
import { Handle, Position, type NodeProps } from '@vue-flow/core'
import { computed } from 'vue'

import type { BoardState, BoardStateCounts } from '@/api/types'
import { STATE_META, percent } from '@/lib/projectBoard'

import BoardStackedBar from './BoardStackedBar.vue'

export interface BoardNodeData {
  kind: 'group' | 'task'
  title: string
  caption: string
  state: BoardState
  counts?: BoardStateCounts
  /** Not part of the current filter - an outside task the shown ones depend on. */
  external?: boolean
  /** Outside the selected node's dependency chain while something is selected. */
  dimmed?: boolean
  selected?: boolean
}

const props = defineProps<NodeProps<BoardNodeData>>()

const meta = computed(() => STATE_META[props.data.state])
const counts = computed<Record<BoardState, number> | null>(() =>
  props.data.counts
    ? {
        DONE: props.data.counts.done,
        IN_PROGRESS: props.data.counts.inProgress,
        WAITING: props.data.counts.waiting,
        READY: props.data.counts.ready,
        BLOCKED: props.data.counts.blocked,
      }
    : null,
)
</script>

<template>
  <div
    class="flex w-[232px] cursor-pointer flex-col gap-1.5 rounded-xl border bg-panel px-3 py-2.5 transition duration-150"
    :class="[
      data.selected ? 'border-accent ring-2 ring-accent/30' : 'border-border hover:border-border-strong',
      data.external ? 'border-dashed opacity-70' : '',
      data.dimmed ? 'opacity-25' : '',
    ]"
    :style="{ boxShadow: `inset 3px 0 0 ${meta.css}` }"
  >
    <Handle type="target" :position="Position.Left" class="!size-1.5 !min-w-0 !border-0 !bg-border-strong" />
    <div class="flex items-center justify-between gap-2">
      <span class="min-w-0 truncate font-mono text-[10.5px] text-faint">{{ data.caption }}</span>
      <span class="inline-flex shrink-0 items-center gap-1 text-[10.5px] font-medium" :class="meta.text">
        <span class="size-1.5 rounded-full" :class="meta.fill" />
        {{ meta.label }}
      </span>
    </div>
    <p class="line-clamp-2 text-[12.5px] leading-snug font-medium text-content">{{ data.title }}</p>
    <template v-if="counts && data.counts">
      <BoardStackedBar :counts="counts" :total="data.counts.total" :height="5" />
      <p class="text-[10.5px] text-muted tabular-nums">
        {{ data.counts.done }} / {{ data.counts.total }} · {{ percent(data.counts.done, data.counts.total) }}%
      </p>
    </template>
    <Handle type="source" :position="Position.Right" class="!size-1.5 !min-w-0 !border-0 !bg-border-strong" />
  </div>
</template>
