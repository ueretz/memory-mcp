<script setup lang="ts">
import { computed, ref, toRef } from 'vue'

import { fetchEntries } from '@/api/client'
import { MEMORY_TYPES, type MemoryType } from '@/api/types'
import AppIcon from '@/components/AppIcon.vue'
import EmptyState from '@/components/EmptyState.vue'
import EntryCard from '@/components/EntryCard.vue'
import ErrorState from '@/components/ErrorState.vue'
import PageHeader from '@/components/PageHeader.vue'
import SkeletonRows from '@/components/SkeletonRows.vue'
import { useAsyncData } from '@/composables/useAsyncData'
import { projectLocation } from '@/lib/links'

const props = defineProps<{ project: string }>()

const project = toRef(props, 'project')
const typeFilter = ref<MemoryType | null>(null)

const { data: entries, error, loading, reload } = useAsyncData(() => fetchEntries(project.value, null), [project])

const visibleEntries = computed(() =>
  (entries.value ?? []).filter((entry) => !typeFilter.value || entry.type === typeFilter.value),
)
</script>

<template>
  <div>
    <PageHeader eyebrow="Common" :title="project" subtitle="Project-level entries that aren't scoped to a task or filed in a folder.">
      <template #actions>
        <RouterLink
          :to="projectLocation(project)"
          class="inline-flex items-center gap-2 rounded-lg border border-border bg-panel px-3 py-2 text-[13px] font-medium text-content transition hover:border-accent/40 hover:text-accent"
        >
          <AppIcon name="arrowLeft" class="size-4" />
          Back
        </RouterLink>
      </template>
    </PageHeader>

    <section>
      <div class="mb-3 flex flex-wrap items-center justify-between gap-3">
        <h2 class="flex items-center gap-2 text-[13px] font-semibold tracking-wide text-content uppercase">
          <AppIcon name="document" class="size-4 text-faint" />
          Entries
          <span class="rounded-full bg-elevated px-1.5 py-0.5 text-[11px] font-medium text-muted tabular-nums">
            {{ visibleEntries.length }}
          </span>
        </h2>

        <div class="flex flex-wrap items-center gap-1">
          <button
            type="button"
            class="rounded-full px-2.5 py-1 text-[11.5px] font-medium transition"
            :class="typeFilter === null ? 'bg-accent-soft text-accent' : 'text-muted hover:bg-elevated hover:text-content'"
            @click="typeFilter = null"
          >
            All
          </button>
          <button
            v-for="type in MEMORY_TYPES"
            :key="type"
            type="button"
            class="rounded-full px-2.5 py-1 text-[11.5px] font-medium transition"
            :class="typeFilter === type ? 'bg-accent-soft text-accent' : 'text-muted hover:bg-elevated hover:text-content'"
            @click="typeFilter = type"
          >
            {{ type }}
          </button>
        </div>
      </div>

      <ErrorState v-if="error" :message="error" @retry="reload" />
      <SkeletonRows v-else-if="loading" :rows="3" />
      <EmptyState
        v-else-if="visibleEntries.length === 0"
        icon="document"
        :title="typeFilter ? `No ${typeFilter} entries` : 'No common entries yet'"
        hint="Anything Claude saves without a task scope shows up in this list."
      />
      <div v-else class="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <EntryCard v-for="entry in visibleEntries" :key="entry.name" :entry="entry" />
      </div>
    </section>
  </div>
</template>
