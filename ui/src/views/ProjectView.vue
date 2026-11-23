<script setup lang="ts">
import { computed, ref, toRef } from 'vue'
import { useRouter } from 'vue-router'

import { deleteProject, fetchEntries, fetchFolders, fetchProjectBoard, fetchSettings, fetchStats, fetchTasks } from '@/api/client'
import AppIcon from '@/components/AppIcon.vue'
import BoardStackedBar from '@/components/BoardStackedBar.vue'
import CommonCard from '@/components/CommonCard.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import EmptyState from '@/components/EmptyState.vue'
import ErrorState from '@/components/ErrorState.vue'
import FolderCard from '@/components/FolderCard.vue'
import PageHeader from '@/components/PageHeader.vue'
import SkeletonRows from '@/components/SkeletonRows.vue'
import TaskCard from '@/components/TaskCard.vue'
import { useAsyncData } from '@/composables/useAsyncData'
import { dataVersion } from '@/lib/dataVersion'
import { relativeTime } from '@/lib/format'
import { boardLocation, graphLocation } from '@/lib/links'
import { STATE_META, percent, summaryCounts } from '@/lib/projectBoard'

const props = defineProps<{ project: string }>()

const project = toRef(props, 'project')
const { data: common } = useAsyncData(() => fetchEntries(project.value, null), [project])

const { data: board, error: boardError, reload: reloadBoard } = useAsyncData(
  () => fetchProjectBoard(project.value),
  [project],
)
const boardSummary = computed(() => board.value?.summary ?? null)
const boardPercent = computed(() =>
  boardSummary.value ? percent(boardSummary.value.doneTasks, boardSummary.value.totalTasks) : 0,
)
const boardStats = computed(() => {
  const summary = boardSummary.value
  if (!summary) {
    return []
  }
  return [
    { label: 'Всего задач', value: summary.totalTasks, dot: null },
    { label: STATE_META.DONE.label, value: summary.doneTasks, dot: STATE_META.DONE.fill },
    { label: STATE_META.IN_PROGRESS.label, value: summary.inProgressTasks, dot: STATE_META.IN_PROGRESS.fill },
    { label: STATE_META.WAITING.label, value: summary.waitingTasks, dot: STATE_META.WAITING.fill },
  ]
})

const { data: tasks, loading: tasksLoading } = useAsyncData(() => fetchTasks(project.value), [project])

const { data: stats, loading: statsLoading } = useAsyncData(() => fetchStats(project.value, null, 30), [project])

const { data: folders } = useAsyncData(() => fetchFolders(project.value, null, null), [project])

const { data: settings } = useAsyncData(fetchSettings, [dataVersion])

const pipelinesEnabled = computed(
  () => settings.value?.some((s) => s.key === 'feature.pipelines.enabled' && s.value === 'true') ?? false,
)

const activeTasks = computed(() => (tasks.value ?? []).filter((task) => task.status === 'ACTIVE'))
// Done and cancelled share the collapsed section: both are finished as far as the page is
// concerned, and a status that matched no group at all would drop its tasks off the page.
const closedTasks = computed(() =>
  (tasks.value ?? []).filter((task) => task.status === 'DONE' || task.status === 'CANCELLED'),
)

const router = useRouter()
const showDeleteConfirm = ref(false)
const deleting = ref(false)
const deleteError = ref<string | null>(null)

const deleteMessage = computed(() => {
  const parts: string[] = []
  if (tasks.value?.length) {
    parts.push(`${tasks.value.length} ${tasks.value.length === 1 ? 'task' : 'tasks'}`)
  }
  if (board.value) {
    parts.push('the board')
  }
  if (common.value?.length) {
    parts.push(`${common.value.length} common ${common.value.length === 1 ? 'entry' : 'entries'}`)
  }
  const impact = parts.length ? ` This permanently deletes ${parts.join(', ')} (and everything under them).` : ''
  return `Delete project "${project.value}"?${impact} This can't be undone.`
})

async function confirmDelete() {
  deleting.value = true
  deleteError.value = null
  try {
    await deleteProject(project.value)
    await router.push({ name: 'projects' })
  } catch (cause) {
    deleteError.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    deleting.value = false
    showDeleteConfirm.value = false
  }
}
</script>

<template>
  <div>
    <PageHeader
      eyebrow="Project"
      :title="project"
      subtitle="The board, folders and common memory live here; task-scoped notes are grouped below."
    >
      <template #actions>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-lg border border-border bg-panel px-3 py-2 text-[13px] font-medium text-content transition hover:border-red-500/50 hover:text-red-600"
          @click="showDeleteConfirm = true"
        >
          <AppIcon name="trash" class="size-4" />
          Delete
        </button>
        <RouterLink
          v-if="pipelinesEnabled"
          :to="{ name: 'pipelines' }"
          class="inline-flex items-center gap-2 rounded-lg border border-border bg-panel px-3 py-2 text-[13px] font-medium text-content transition hover:border-accent/40 hover:text-accent"
        >
          <AppIcon name="task" class="size-4" />
          Pipelines
        </RouterLink>
        <RouterLink
          :to="graphLocation(project)"
          class="inline-flex items-center gap-2 rounded-lg border border-border bg-panel px-3 py-2 text-[13px] font-medium text-content transition hover:border-accent/40 hover:text-accent"
        >
          <AppIcon name="graph" class="size-4" />
          Graph
        </RouterLink>
      </template>
    </PageHeader>

    <ErrorState v-if="boardError" :message="boardError" class="mb-9" @retry="reloadBoard" />
    <RouterLink
      v-else-if="board && boardSummary"
      :to="boardLocation(project)"
      class="group mb-9 flex flex-col gap-4 rounded-2xl border border-border bg-panel p-5 transition duration-200 hover:border-accent/40 hover:shadow-panel"
    >
      <div class="flex items-start justify-between gap-4">
        <div class="flex min-w-0 flex-col gap-0.5">
          <h2 class="flex items-center gap-2 text-[13px] font-semibold tracking-wide text-content uppercase">
            <AppIcon name="chart" class="size-4 text-faint" />
            Board
            <span class="truncate font-normal tracking-normal text-muted normal-case">· {{ board.title }}</span>
          </h2>
          <p class="truncate text-[12px] text-faint">
            <template v-if="boardSummary.currentStage">Сейчас: {{ boardSummary.currentStage }} · </template>обновлено
            {{ relativeTime(board.updatedAt) }}
          </p>
        </div>
        <span class="inline-flex shrink-0 items-center gap-1 text-[12.5px] text-muted transition group-hover:text-accent">
          Открыть борду
          <AppIcon name="chevron" class="size-3.5 transition group-hover:translate-x-0.5" />
        </span>
      </div>

      <div class="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <div v-for="stat in boardStats" :key="stat.label" class="rounded-xl bg-elevated/60 px-3.5 py-3">
          <p class="text-2xl font-semibold tracking-tight text-content tabular-nums">{{ stat.value }}</p>
          <p class="mt-0.5 flex items-center gap-1.5 text-[12px] text-muted">
            <span v-if="stat.dot" class="size-2 rounded-full" :class="stat.dot" />
            {{ stat.label }}
          </p>
        </div>
      </div>

      <div class="flex items-center gap-3">
        <BoardStackedBar :counts="summaryCounts(boardSummary)" :total="boardSummary.totalTasks" :height="8" class="flex-1" />
        <span class="shrink-0 text-[13px] font-semibold text-content tabular-nums">{{ boardPercent }}%</span>
      </div>
    </RouterLink>

    <section class="mb-9">
      <h2 class="mb-3 flex items-center gap-2 text-[13px] font-semibold tracking-wide text-content uppercase">
        <AppIcon name="folder" class="size-4 text-faint" />
        Folders
        <span class="rounded-full bg-elevated px-1.5 py-0.5 text-[11px] font-medium text-muted tabular-nums">
          {{ (folders?.length ?? 0) + 1 }}
        </span>
      </h2>
      <div class="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <CommonCard :project-scope="project" :count="common?.length ?? null" />
        <FolderCard v-for="folder in folders" :key="folder.name" :folder="folder" :project-scope="project" />
      </div>
    </section>

    <section class="mb-9 rounded-2xl border border-border bg-panel p-5">
      <h2 class="mb-4 flex items-center gap-2 text-[13px] font-semibold tracking-wide text-content uppercase">
        <AppIcon name="chart" class="size-4 text-faint" />
        Activity
      </h2>
      <SkeletonRows v-if="statsLoading" :rows="1" />
      <div v-else-if="stats" class="flex flex-wrap gap-8">
        <div>
          <p class="text-2xl font-semibold tracking-tight text-content tabular-nums">
            {{ stats.totals.totalEvents }}
          </p>
          <p class="mt-1 text-[12px] text-faint">Events · last 30 days</p>
        </div>
        <div v-if="stats.topEntries[0]" class="min-w-0">
          <p class="truncate text-2xl font-semibold tracking-tight text-content">
            {{ stats.topEntries[0].name }}
          </p>
          <p class="mt-1 text-[12px] text-faint">Most accessed</p>
        </div>
      </div>
    </section>

    <section>
      <h2 class="mb-3 flex items-center gap-2 text-[13px] font-semibold tracking-wide text-content uppercase">
        <AppIcon name="task" class="size-4 text-faint" />
        Tasks
        <span class="rounded-full bg-elevated px-1.5 py-0.5 text-[11px] font-medium text-muted tabular-nums">
          {{ tasks?.length ?? 0 }}
        </span>
      </h2>

      <SkeletonRows v-if="tasksLoading" :rows="2" />
      <EmptyState
        v-else-if="!tasks?.length"
        icon="task"
        title="No tasks yet"
        hint="Ask Claude to scope work to a task and its notes get their own space."
      />
      <div v-else>
        <div class="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <TaskCard
            v-for="task in activeTasks"
            :key="task.taskKey"
            :task="task"
            :project-scope="project"
          />
        </div>

        <details v-if="closedTasks.length" class="group pt-4">
          <summary
            class="inline-flex cursor-pointer list-none items-center gap-1.5 rounded-lg px-1 py-1.5 text-[12.5px] text-muted transition hover:text-content"
          >
            <AppIcon name="chevron" class="size-3 transition group-open:rotate-90" />
            {{ closedTasks.length }} closed
          </summary>
          <div class="mt-3 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <TaskCard
              v-for="task in closedTasks"
              :key="task.taskKey"
              :task="task"
              :project-scope="project"
            />
          </div>
        </details>
      </div>
    </section>

    <ConfirmDialog
      :open="showDeleteConfirm"
      title="Delete this project?"
      :message="deleteMessage"
      :loading="deleting"
      @confirm="confirmDelete"
      @cancel="showDeleteConfirm = false"
    />
    <p v-if="deleteError" class="mt-3 text-[12.5px] text-red-600">{{ deleteError }}</p>
  </div>
</template>
