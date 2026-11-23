<script setup lang="ts">
import { commonLocation } from '@/lib/links'

import AppIcon from './AppIcon.vue'
import ConstellationField from './ConstellationField.vue'

defineProps<{ projectScope: string; count: number | null }>()
</script>

<template>
  <RouterLink
    :to="commonLocation(projectScope)"
    class="group flex flex-col overflow-hidden rounded-2xl border border-border bg-panel transition duration-200 hover:-translate-y-1 hover:border-accent/40 hover:shadow-panel"
  >
    <div
      class="relative flex h-24 shrink-0 items-center justify-center overflow-hidden"
      style="background: linear-gradient(135deg, color-mix(in oklab, var(--color-accent) 16%, transparent), color-mix(in oklab, var(--color-accent) 4%, transparent))"
    >
      <ConstellationField :density="22" class="opacity-0 transition-opacity duration-300 group-hover:opacity-100" />
      <AppIcon name="document" class="relative size-9 text-accent" />
    </div>

    <div class="flex flex-1 flex-col gap-1.5 p-3.5">
      <span class="flex items-center gap-2 truncate text-[13.5px] font-semibold text-content">
        Common
        <span
          v-if="count !== null"
          class="rounded-full bg-elevated px-1.5 py-0.5 text-[11px] font-medium text-muted tabular-nums"
        >
          {{ count }}
        </span>
      </span>
      <span class="line-clamp-2 text-[12.5px] leading-snug text-muted">
        Project-level entries outside tasks and folders
      </span>
    </div>
  </RouterLink>
</template>
