<script setup lang="ts">
import { computed, toRef } from 'vue'

import { fetchProjectBoard } from '@/api/client'
import AppIcon from '@/components/AppIcon.vue'
import BoardProgressBar from '@/components/BoardProgressBar.vue'
import EmptyState from '@/components/EmptyState.vue'
import ErrorState from '@/components/ErrorState.vue'
import SkeletonRows from '@/components/SkeletonRows.vue'
import { useAsyncData } from '@/composables/useAsyncData'
import { useTheme } from '@/composables/useTheme'
import { relativeTime } from '@/lib/format'
import { boardHtmlHref, projectLocation } from '@/lib/links'
import { BOARD_SANDBOX, withTheme } from '@/lib/reportTheme'

const props = defineProps<{ project: string }>()

const project = toRef(props, 'project')
const { data: board, error, loading, reload } = useAsyncData(() => fetchProjectBoard(project.value), [project])

const { isDark } = useTheme()
const themedContent = computed(() => (board.value ? withTheme(board.value.content, isDark.value) : ''))
</script>

<template>
  <div class="flex h-screen flex-col bg-bg">
    <header class="flex h-14 shrink-0 items-center gap-4 border-b border-border bg-bg px-4 sm:px-6">
      <RouterLink
        :to="projectLocation(project)"
        class="-ml-1 inline-flex shrink-0 items-center gap-1 rounded-lg p-1.5 text-muted transition hover:bg-elevated hover:text-content"
      >
        <AppIcon name="chevron" class="size-4 rotate-180" />
        <span class="hidden text-[13px] sm:inline">{{ project }}</span>
      </RouterLink>

      <h1 class="shrink-0 text-[14px] font-semibold text-content">Board</h1>
      <BoardProgressBar v-if="board" :progress="board" compact class="hidden w-64 md:flex" />
      <span v-if="board" class="hidden shrink-0 text-[12px] text-faint lg:inline">
        updated {{ relativeTime(board.updatedAt) }}
      </span>

      <div class="flex-1" />

      <a
        v-if="board"
        :href="boardHtmlHref(project)"
        class="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-border bg-panel px-2.5 py-1.5 text-[12.5px] text-content transition hover:border-accent/40 hover:text-accent"
      >
        <AppIcon name="download" class="size-3.5" />
        <span class="hidden sm:inline">Download HTML</span>
      </a>
    </header>

    <ErrorState v-if="error" :message="error" class="m-6" @retry="reload" />
    <SkeletonRows v-else-if="loading" :rows="4" class="m-6" />
    <EmptyState
      v-else-if="!board"
      icon="chart"
      title="This project has no board yet"
      hint="Claude creates one with project_board_save when a project has a lot of tracked work."
      class="m-6"
    />
    <iframe
      v-else
      :srcdoc="themedContent"
      :sandbox="BOARD_SANDBOX"
      class="min-h-0 flex-1 border-0"
      :class="isDark ? 'bg-[#0d0d12]' : 'bg-white'"
      title="Project board"
    />
  </div>
</template>
