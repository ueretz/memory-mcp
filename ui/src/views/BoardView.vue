<script setup lang="ts">
import { computed, ref, toRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { fetchProjectBoard } from '@/api/client'
import type { BoardState, BoardTask } from '@/api/types'
import AppIcon from '@/components/AppIcon.vue'
import BoardBurnup from '@/components/BoardBurnup.vue'
import BoardDependencyGraph from '@/components/BoardDependencyGraph.vue'
import BoardStackedBar from '@/components/BoardStackedBar.vue'
import BoardStateBadge from '@/components/BoardStateBadge.vue'
import BoardTaskPanel from '@/components/BoardTaskPanel.vue'
import EmptyState from '@/components/EmptyState.vue'
import ErrorState from '@/components/ErrorState.vue'
import PageHeader from '@/components/PageHeader.vue'
import SkeletonRows from '@/components/SkeletonRows.vue'
import { useAsyncData } from '@/composables/useAsyncData'
import { projectLocation } from '@/lib/links'
import {
  STATES,
  STATE_META,
  countByState,
  forecast,
  isUrl,
  percent,
  ruRelative,
  shortDate,
  summaryCounts,
  type Measure,
} from '@/lib/projectBoard'

const props = defineProps<{ project: string }>()

const project = toRef(props, 'project')
const { data: board, error, loading, reload } = useAsyncData(() => fetchProjectBoard(project.value), [project])

const route = useRoute()
const router = useRouter()

type Tab = 'overview' | 'tasks' | 'deps'
const TABS: Array<{ id: Tab; label: string; icon: string }> = [
  { id: 'overview', label: 'Обзор', icon: 'chart' },
  { id: 'tasks', label: 'Задачи', icon: 'task' },
  { id: 'deps', label: 'Зависимости', icon: 'graph' },
]

/** Tab and open task live in the query string, so a view of the board can be linked. */
const tab = computed<Tab>(() => (['tasks', 'deps'].includes(route.query.tab as string) ? (route.query.tab as Tab) : 'overview'))
const openKey = computed(() => (route.query.task as string | undefined) ?? null)

function setQuery(patch: Record<string, string | null>) {
  const query = { ...route.query, ...patch }
  Object.keys(query).forEach((key) => query[key] === null && delete query[key])
  router.replace({ query })
}
const setTab = (id: Tab) => setQuery({ tab: id === 'overview' ? null : id })
const openTask = (key: string | null) => setQuery({ task: key })

const tasks = computed(() => board.value?.tasks ?? [])
const taskByKey = computed(() => new Map(tasks.value.map((task) => [task.key, task])))
const openTaskValue = computed(() => (openKey.value ? (taskByKey.value.get(openKey.value) ?? null) : null))
const groupTitle = (key: string | null) => board.value?.groups.find((group) => group.key === key)?.title ?? null

// ---- headline ----
const summary = computed(() => board.value?.summary ?? null)
const donePercent = computed(() => (summary.value ? percent(summary.value.doneTasks, summary.value.totalTasks) : 0))
const measure = ref<Measure>('tasks')
const plan = computed(() => (board.value ? forecast(board.value.history, measure.value) : null))
const paceLabel = computed(() => {
  if (!plan.value) return ''
  const unit = measure.value === 'tasks' ? 'задач' : 'очков'
  return `${plan.value.ratePerDay.toFixed(plan.value.ratePerDay < 10 ? 1 : 0)} ${unit}/день за ${plan.value.windowDays} дн.`
})

// ---- overview: what to do now ----
const inProgress = computed(() => tasks.value.filter((task) => task.state === 'IN_PROGRESS'))
const waiting = computed(() => tasks.value.filter((task) => task.state === 'WAITING'))
const ready = computed(() =>
  tasks.value
    .filter((task) => task.state === 'READY')
    .sort((a, b) => b.unblocks - a.unblocks || b.blocking.length - a.blocking.length),
)
const READY_LIMIT = 8
const showAllReady = ref(false)

// ---- overview: stages ----
const stageRows = computed(() => {
  if (!board.value) return []
  const rows = board.value.stages.map((stage) => {
    const members = tasks.value.filter((task) => task.stage === stage.key)
    return {
      key: stage.key,
      title: stage.title,
      description: stage.description,
      tasks: members,
      counts: countByState(members),
      groups: board.value!.groups.filter((group) => group.stage === stage.key),
    }
  })
  const loose = tasks.value.filter((task) => !task.stage)
  if (loose.length) {
    rows.push({
      key: '',
      title: 'Без этапа',
      description: null,
      tasks: loose,
      counts: countByState(loose),
      groups: board.value.groups.filter((group) => !group.stage),
    })
  }
  return rows
})

// ---- tasks tab ----
const search = ref('')
const stateFilter = ref<BoardState | null>(null)
const stageFilter = ref('')
const groupFilter = ref('')

watch(stageFilter, () => {
  if (groupFilter.value && !board.value?.groups.some((g) => g.key === groupFilter.value && (!stageFilter.value || g.stage === stageFilter.value))) {
    groupFilter.value = ''
  }
})

const filtered = computed(() => {
  const needle = search.value.trim().toLowerCase()
  return tasks.value.filter(
    (task) =>
      (!stateFilter.value || task.state === stateFilter.value) &&
      (!stageFilter.value || task.stage === stageFilter.value) &&
      (!groupFilter.value || task.group === groupFilter.value) &&
      (!needle || `${task.key} ${task.title} ${task.description ?? ''} ${task.note ?? ''}`.toLowerCase().includes(needle)),
  )
})
const filteredCounts = computed(() => countByState(tasks.value.filter(
  (task) => (!stageFilter.value || task.stage === stageFilter.value) && (!groupFilter.value || task.group === groupFilter.value),
)))
const groupsForFilter = computed(() =>
  (board.value?.groups ?? []).filter((group) => !stageFilter.value || group.stage === stageFilter.value),
)
const filteredByStage = computed(() => {
  const order = new Map((board.value?.stages ?? []).map((stage, index) => [stage.key, index]))
  const buckets = new Map<string, BoardTask[]>()
  filtered.value.forEach((task) => (buckets.get(task.stage ?? '') ?? buckets.set(task.stage ?? '', []).get(task.stage ?? '')!).push(task))
  return [...buckets.entries()]
    .sort(([a], [b]) => (order.get(a) ?? 99) - (order.get(b) ?? 99))
    .map(([key, list]) => ({
      key,
      title: board.value?.stages.find((stage) => stage.key === key)?.title ?? 'Без этапа',
      tasks: list,
    }))
})
/** Fully done stages start collapsed in the task list; a toggle flips a stage either way. */
const toggledStages = ref(new Set<string>())
const isCollapsed = (bucket: { key: string; tasks: BoardTask[] }) =>
  bucket.tasks.every((task) => task.state === 'DONE') !== toggledStages.value.has(bucket.key)
function toggleStage(key: string) {
  const next = new Set(toggledStages.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  toggledStages.value = next
}
const openDepsCount = (task: BoardTask) => task.dependsOn.filter((key) => taskByKey.value.get(key)?.state !== 'DONE').length

function filterByState(state: BoardState) {
  stateFilter.value = stateFilter.value === state ? null : state
  setTab('tasks')
}

// ---- dependencies tab ----
const graphMode = ref<'groups' | 'tasks'>('groups')
const graphScope = ref<string | null>(null)
const graphSelected = ref<string | null>(null)

watch(board, (value) => {
  if (value && graphScope.value === null && value.stages.length) {
    const current = value.stages.find((stage) => tasks.value.some((task) => task.stage === stage.key && task.state !== 'DONE'))
    graphScope.value = `stage:${(current ?? value.stages[0]!).key}`
  }
})

const selectedGroup = computed(() =>
  graphMode.value === 'groups' && graphSelected.value
    ? (board.value?.groups.find((group) => group.key === graphSelected.value) ?? null)
    : null,
)

function onGraphSelect(id: string | null) {
  graphSelected.value = id
  if (graphMode.value === 'tasks' && id) openTask(id)
}

function showGroupTasks(key: string) {
  graphMode.value = 'tasks'
  graphScope.value = `group:${key}`
  graphSelected.value = null
  setTab('deps')
}

function showOnGraph(task: BoardTask) {
  graphMode.value = 'tasks'
  graphScope.value = task.group ? `group:${task.group}` : task.stage ? `stage:${task.stage}` : null
  graphSelected.value = task.key
  setQuery({ tab: 'deps', task: null })
}

function setGraphMode(mode: 'groups' | 'tasks') {
  graphMode.value = mode
  graphSelected.value = null
}
</script>

<template>
  <div>
    <ErrorState v-if="error" :message="error" @retry="reload" />
    <SkeletonRows v-else-if="loading" :rows="5" />
    <EmptyState
      v-else-if="!board"
      icon="chart"
      title="У проекта пока нет борды"
      hint="Агент заводит её через project_board_set, когда в проекте много задач."
    />

    <template v-else-if="summary">
      <PageHeader eyebrow="Борда проекта" :title="board.title" :subtitle="board.description ?? undefined">
        <template #actions>
          <RouterLink
            :to="projectLocation(project)"
            class="inline-flex items-center gap-2 rounded-lg border border-border bg-panel px-3 py-2 text-[13px] font-medium text-content transition hover:border-accent/40 hover:text-accent"
          >
            <AppIcon name="arrowLeft" class="size-4" />
            {{ project }}
          </RouterLink>
        </template>
      </PageHeader>

      <!-- Headline: progress + forecast -->
      <section class="mb-6 grid grid-cols-1 gap-4 lg:grid-cols-[1fr_300px]">
        <div class="rounded-2xl border border-border bg-panel p-5">
          <div class="flex flex-wrap items-end justify-between gap-x-6 gap-y-2">
            <div>
              <p class="text-[12px] text-faint">
                Прогресс<template v-if="summary.currentStage"> · сейчас: {{ summary.currentStage }}</template>
              </p>
              <p class="mt-1 flex items-baseline gap-3">
                <span class="text-[40px] leading-none font-semibold tracking-tight text-content tabular-nums">{{ donePercent }}%</span>
                <span class="text-[13px] text-muted tabular-nums">
                  {{ summary.doneTasks }} из {{ summary.totalTasks }} задач · {{ summary.donePoints }} из {{ summary.totalPoints }} очков
                </span>
              </p>
            </div>
            <p class="text-[12px] text-faint">обновлено {{ ruRelative(board.updatedAt) }}</p>
          </div>

          <BoardStackedBar :counts="summaryCounts(summary)" :total="summary.totalTasks" :height="12" class="mt-4" />

          <div class="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-5">
            <button
              v-for="meta in STATES"
              :key="meta.state"
              type="button"
              class="group flex flex-col items-start gap-0.5 rounded-xl border border-transparent px-3 py-2 text-left transition hover:border-border hover:bg-elevated/60"
              :title="`Показать задачи: ${meta.label}`"
              @click="filterByState(meta.state)"
            >
              <span class="text-[22px] leading-tight font-semibold text-content tabular-nums">
                {{ summaryCounts(summary)[meta.state] }}
              </span>
              <span class="inline-flex items-center gap-1.5 text-[12px] text-muted group-hover:text-content">
                <span class="size-2 rounded-full" :class="meta.fill" />
                {{ meta.label }}
              </span>
            </button>
          </div>
        </div>

        <div class="flex flex-col justify-between gap-3 rounded-2xl border border-border bg-panel p-5">
          <div>
            <p class="text-[12px] text-faint">Прогноз окончания</p>
            <p class="mt-1 text-[28px] leading-tight font-semibold tracking-tight text-content">
              <template v-if="plan?.remaining === 0">Готово</template>
              <template v-else-if="plan?.finish">~{{ shortDate(plan.finish) }}</template>
              <template v-else>—</template>
            </p>
            <p class="mt-1 text-[12px] text-muted">
              <template v-if="plan?.remaining === 0">Все задачи сделаны</template>
              <template v-else-if="plan?.finish">при темпе {{ paceLabel }}</template>
              <template v-else>темп пока не набран</template>
            </p>
          </div>
          <div class="flex flex-col gap-1 text-[12px] text-muted">
            <p class="tabular-nums">Осталось: <span class="font-medium text-content">{{ summary.totalTasks - summary.doneTasks }}</span> задач</p>
            <p class="tabular-nums">{{ board.stages.length }} этапов · {{ board.groups.length }} блоков</p>
          </div>
        </div>
      </section>

      <!-- Tabs -->
      <nav class="mb-5 flex gap-1 border-b border-border" role="tablist">
        <button
          v-for="item in TABS"
          :key="item.id"
          type="button"
          role="tab"
          :aria-selected="tab === item.id"
          class="-mb-px inline-flex items-center gap-2 border-b-2 px-3 py-2.5 text-[13px] font-medium transition"
          :class="tab === item.id ? 'border-accent text-content' : 'border-transparent text-muted hover:text-content'"
          @click="setTab(item.id)"
        >
          <AppIcon :name="item.icon" class="size-4" />
          {{ item.label }}
        </button>
      </nav>

      <!-- Overview -->
      <div v-if="tab === 'overview'" class="flex flex-col gap-6">
        <div class="grid grid-cols-1 gap-4 xl:grid-cols-3">
          <section class="rounded-2xl border border-border bg-panel p-5">
            <h2 class="mb-3 flex items-center gap-2 text-[13px] font-semibold text-content">
              <span class="size-2 rounded-full bg-type-feedback" />
              Ждёт твоего решения
              <span class="ml-auto text-[12px] font-normal text-muted tabular-nums">{{ waiting.length }}</span>
            </h2>
            <p v-if="!waiting.length" class="text-[12.5px] text-faint">Ничего не ждёт</p>
            <ul v-else class="flex flex-col gap-1">
              <li v-for="task in waiting" :key="task.key">
                <button type="button" class="w-full rounded-lg px-2 py-1.5 text-left transition hover:bg-elevated" @click="openTask(task.key)">
                  <p class="truncate text-[12.5px] font-medium text-content">{{ task.title }}</p>
                  <p v-if="task.note" class="line-clamp-2 text-[11.5px] text-muted">{{ task.note }}</p>
                </button>
              </li>
            </ul>
          </section>

          <section class="rounded-2xl border border-border bg-panel p-5">
            <h2 class="mb-3 flex items-center gap-2 text-[13px] font-semibold text-content">
              <span class="size-2 rounded-full bg-agent-in-progress" />
              В работе
              <span class="ml-auto text-[12px] font-normal text-muted tabular-nums">{{ inProgress.length }}</span>
            </h2>
            <p v-if="!inProgress.length" class="text-[12.5px] text-faint">Сейчас ничего не в работе</p>
            <ul v-else class="flex flex-col gap-1">
              <li v-for="task in inProgress" :key="task.key">
                <button type="button" class="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left transition hover:bg-elevated" @click="openTask(task.key)">
                  <span class="min-w-0 flex-1 truncate text-[12.5px] text-content">{{ task.title }}</span>
                  <span v-if="task.link" class="shrink-0 font-mono text-[11px] text-faint">{{ isUrl(task.link) ? 'MR' : task.link }}</span>
                </button>
              </li>
            </ul>
          </section>

          <section class="rounded-2xl border border-border bg-panel p-5">
            <h2 class="mb-3 flex items-center gap-2 text-[13px] font-semibold text-content">
              <span class="size-2 rounded-full bg-accent" />
              Можно начинать
              <span class="ml-auto text-[12px] font-normal text-muted tabular-nums">{{ ready.length }}</span>
            </h2>
            <p v-if="!ready.length" class="text-[12.5px] text-faint">Нет задач без незакрытых зависимостей</p>
            <ul v-else class="flex flex-col gap-1">
              <li v-for="task in showAllReady ? ready : ready.slice(0, READY_LIMIT)" :key="task.key">
                <button type="button" class="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left transition hover:bg-elevated" @click="openTask(task.key)">
                  <span class="min-w-0 flex-1 truncate text-[12.5px] text-content">{{ task.title }}</span>
                  <span
                    v-if="task.unblocks"
                    class="shrink-0 rounded-full bg-accent/12 px-1.5 py-0.5 text-[10.5px] font-medium text-accent tabular-nums"
                    :title="`Откроет ${task.unblocks} задач`"
                  >
                    +{{ task.unblocks }}
                  </span>
                </button>
              </li>
            </ul>
            <button
              v-if="ready.length > READY_LIMIT"
              type="button"
              class="mt-2 px-2 text-[12px] text-muted hover:text-accent"
              @click="showAllReady = !showAllReady"
            >
              {{ showAllReady ? 'Свернуть' : `Ещё ${ready.length - READY_LIMIT}` }}
            </button>
          </section>
        </div>

        <section class="rounded-2xl border border-border bg-panel p-5">
          <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
            <h2 class="text-[13px] font-semibold text-content">Сколько сделано со временем</h2>
            <div class="inline-flex rounded-lg border border-border p-0.5 text-[12px]">
              <button
                v-for="option in (['tasks', 'points'] as const)"
                :key="option"
                type="button"
                class="rounded-md px-2.5 py-1 transition"
                :class="measure === option ? 'bg-accent-soft text-accent' : 'text-muted hover:text-content'"
                @click="measure = option"
              >
                {{ option === 'tasks' ? 'Задачи' : 'Очки' }}
              </button>
            </div>
          </div>
          <BoardBurnup v-if="board.history.length" :history="board.history" :measure="measure" />
          <p v-else class="text-[12.5px] text-faint">История появится после первых изменений.</p>
        </section>

        <section class="rounded-2xl border border-border bg-panel p-5">
          <h2 class="mb-4 text-[13px] font-semibold text-content">Этапы</h2>
          <ol class="flex flex-col divide-y divide-border">
            <li v-for="(stage, index) in stageRows" :key="stage.key" class="flex flex-col gap-2.5 py-4 first:pt-0 last:pb-0">
              <div class="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                <div class="flex min-w-0 items-baseline gap-2">
                  <span v-if="stage.key" class="text-[12px] text-faint tabular-nums">{{ index }}</span>
                  <h3 class="text-[14px] font-semibold text-content">{{ stage.title }}</h3>
                  <span v-if="stage.description" class="hidden truncate text-[12px] text-muted md:inline">{{ stage.description }}</span>
                </div>
                <span class="text-[12.5px] text-muted tabular-nums">
                  {{ stage.counts.DONE }} / {{ stage.tasks.length }} ·
                  <span class="font-medium text-content">{{ percent(stage.counts.DONE, stage.tasks.length) }}%</span>
                </span>
              </div>
              <BoardStackedBar :counts="stage.counts" :total="stage.tasks.length" :height="8" />
              <div v-if="stage.groups.length" class="flex flex-wrap gap-1.5">
                <button
                  v-for="group in stage.groups"
                  :key="group.key"
                  type="button"
                  class="inline-flex items-center gap-1.5 rounded-full border border-border px-2.5 py-1 text-[11.5px] text-content transition hover:border-accent/40 hover:text-accent"
                  :title="`${group.title}: ${STATE_META[group.state].label}, ${group.counts.done} из ${group.counts.total}`"
                  @click="showGroupTasks(group.key)"
                >
                  <span class="size-1.5 rounded-full" :class="STATE_META[group.state].fill" />
                  {{ group.title }}
                  <span class="text-muted tabular-nums">{{ group.counts.done }}/{{ group.counts.total }}</span>
                </button>
              </div>
            </li>
          </ol>
        </section>
      </div>

      <!-- Tasks -->
      <div v-else-if="tab === 'tasks'" class="flex flex-col gap-4">
        <div class="flex flex-wrap items-center gap-2">
          <label class="relative min-w-[220px] flex-1">
            <AppIcon name="search" class="pointer-events-none absolute top-1/2 left-3 size-3.5 -translate-y-1/2 text-faint" />
            <input
              v-model="search"
              type="search"
              placeholder="Поиск по задачам"
              class="w-full rounded-lg border border-border bg-panel py-2 pr-3 pl-8 text-[13px] text-content placeholder:text-faint focus:border-accent/50 focus:outline-none"
            />
          </label>
          <select v-model="stageFilter" class="rounded-lg border border-border bg-panel px-2.5 py-2 text-[13px] text-content">
            <option value="">Все этапы</option>
            <option v-for="stage in board.stages" :key="stage.key" :value="stage.key">{{ stage.title }}</option>
          </select>
          <select v-model="groupFilter" class="rounded-lg border border-border bg-panel px-2.5 py-2 text-[13px] text-content">
            <option value="">Все блоки</option>
            <option v-for="group in groupsForFilter" :key="group.key" :value="group.key">{{ group.title }}</option>
          </select>
        </div>
        <div class="flex flex-wrap gap-1">
          <button
            type="button"
            class="rounded-full px-2.5 py-1 text-[12px] font-medium transition"
            :class="stateFilter === null ? 'bg-accent-soft text-accent' : 'text-muted hover:bg-elevated hover:text-content'"
            @click="stateFilter = null"
          >
            Все
          </button>
          <button
            v-for="meta in STATES"
            :key="meta.state"
            type="button"
            class="inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[12px] font-medium transition"
            :class="stateFilter === meta.state ? 'bg-accent-soft text-accent' : 'text-muted hover:bg-elevated hover:text-content'"
            @click="stateFilter = stateFilter === meta.state ? null : meta.state"
          >
            <span class="size-1.5 rounded-full" :class="meta.fill" />
            {{ meta.label }}
            <span class="tabular-nums opacity-70">{{ filteredCounts[meta.state] }}</span>
          </button>
        </div>

        <EmptyState v-if="!filtered.length" icon="task" title="Нет задач под фильтр" />
        <section
          v-for="bucket in filteredByStage"
          :key="bucket.key"
          class="overflow-hidden rounded-2xl border border-border bg-panel"
        >
          <button
            type="button"
            class="flex w-full items-center gap-2 bg-elevated/40 px-4 py-2.5 text-left text-[12.5px] font-semibold text-content transition hover:bg-elevated/70"
            :class="isCollapsed(bucket) ? '' : 'border-b border-border'"
            :aria-expanded="!isCollapsed(bucket)"
            @click="toggleStage(bucket.key)"
          >
            <AppIcon name="chevron" class="size-3 text-muted transition" :class="isCollapsed(bucket) ? '' : 'rotate-90'" />
            {{ bucket.title }}
            <span class="ml-auto font-normal text-muted tabular-nums">
              {{ bucket.tasks.filter((task) => task.state === 'DONE').length }} / {{ bucket.tasks.length }} сделано
            </span>
          </button>
          <ul v-if="!isCollapsed(bucket)" class="divide-y divide-border">
            <li v-for="task in bucket.tasks" :key="task.key">
              <button
                type="button"
                class="grid w-full grid-cols-[auto_1fr_auto] items-center gap-x-3 gap-y-0.5 px-4 py-2.5 text-left transition hover:bg-elevated/50 md:grid-cols-[132px_1fr_160px_70px_90px]"
                :class="openKey === task.key ? 'bg-accent-soft/50' : ''"
                @click="openTask(task.key)"
              >
                <BoardStateBadge :state="task.state" size="sm" class="justify-self-start" />
                <span class="min-w-0">
                  <span class="block truncate text-[13px] text-content">{{ task.title }}</span>
                  <span class="block truncate font-mono text-[10.5px] text-faint">{{ task.key }}</span>
                </span>
                <span class="hidden truncate text-[12px] text-muted md:block">{{ groupTitle(task.group) ?? '—' }}</span>
                <span class="hidden text-[12px] text-muted tabular-nums md:block">{{ task.size ?? 'S' }}</span>
                <span class="text-right text-[11.5px] text-muted tabular-nums">
                  <template v-if="task.state === 'BLOCKED'">ждёт {{ openDepsCount(task) }}</template>
                  <template v-else-if="task.unblocks">+{{ task.unblocks }}</template>
                  <template v-else-if="task.link && !isUrl(task.link)">{{ task.link }}</template>
                </span>
              </button>
            </li>
          </ul>
        </section>
      </div>

      <!-- Dependencies -->
      <div v-else class="flex flex-col gap-3">
        <div class="flex flex-wrap items-center gap-2">
          <div class="inline-flex rounded-lg border border-border bg-panel p-0.5 text-[12.5px]">
            <button
              type="button"
              class="rounded-md px-3 py-1.5 transition"
              :class="graphMode === 'groups' ? 'bg-accent-soft text-accent' : 'text-muted hover:text-content'"
              @click="setGraphMode('groups')"
            >
              Блоки
            </button>
            <button
              type="button"
              class="rounded-md px-3 py-1.5 transition"
              :class="graphMode === 'tasks' ? 'bg-accent-soft text-accent' : 'text-muted hover:text-content'"
              @click="setGraphMode('tasks')"
            >
              Задачи
            </button>
          </div>
          <select
            v-if="graphMode === 'tasks'"
            :value="graphScope ?? ''"
            class="rounded-lg border border-border bg-panel px-2.5 py-2 text-[13px] text-content"
            @change="graphScope = ($event.target as HTMLSelectElement).value || null; graphSelected = null"
          >
            <option value="">Все задачи ({{ tasks.length }})</option>
            <optgroup label="Этап">
              <option v-for="stage in board.stages" :key="stage.key" :value="`stage:${stage.key}`">{{ stage.title }}</option>
            </optgroup>
            <optgroup label="Блок">
              <option v-for="group in board.groups" :key="group.key" :value="`group:${group.key}`">{{ group.title }}</option>
            </optgroup>
          </select>
          <p class="text-[12px] text-faint">
            Слева — то, от чего зависят задачи справа. Нажми на карточку, чтобы подсветить её цепочку.
            <template v-if="graphMode === 'tasks'">Пунктиром — задачи из других блоков, которых ждут показанные.</template>
          </p>
        </div>

        <div class="relative h-[72vh]">
          <BoardDependencyGraph
            :board="board"
            :mode="graphMode"
            :scope="graphScope"
            :selected="graphSelected"
            @select="onGraphSelect"
          />
          <div
            v-if="selectedGroup"
            class="absolute bottom-3 left-14 z-10 flex w-[320px] flex-col gap-2 rounded-xl border border-border bg-panel p-4 shadow-panel"
          >
            <div class="flex items-center justify-between gap-2">
              <h3 class="truncate text-[14px] font-semibold text-content">{{ selectedGroup.title }}</h3>
              <BoardStateBadge :state="selectedGroup.state" size="sm" />
            </div>
            <p v-if="selectedGroup.description" class="line-clamp-3 text-[12px] text-muted">{{ selectedGroup.description }}</p>
            <BoardStackedBar
              :counts="{
                DONE: selectedGroup.counts.done,
                IN_PROGRESS: selectedGroup.counts.inProgress,
                WAITING: selectedGroup.counts.waiting,
                READY: selectedGroup.counts.ready,
                BLOCKED: selectedGroup.counts.blocked,
              }"
              :total="selectedGroup.counts.total"
              :height="6"
            />
            <p class="text-[12px] text-muted tabular-nums">
              {{ selectedGroup.counts.done }} из {{ selectedGroup.counts.total }} задач
              <template v-if="selectedGroup.dependsOnGroups.length"> · зависит от {{ selectedGroup.dependsOnGroups.length }} блоков</template>
            </p>
            <button
              type="button"
              class="mt-1 inline-flex items-center justify-center gap-2 rounded-lg bg-accent px-3 py-1.5 text-[12.5px] font-medium text-accent-fg transition hover:bg-accent-hover"
              @click="showGroupTasks(selectedGroup.key)"
            >
              Показать задачи блока
            </button>
          </div>
        </div>
      </div>

      <Transition
        enter-active-class="transition duration-200 ease-out"
        enter-from-class="translate-x-6 opacity-0"
        leave-active-class="transition duration-150 ease-in"
        leave-to-class="translate-x-6 opacity-0"
      >
        <BoardTaskPanel
          v-if="openTaskValue"
          :key="openTaskValue.key"
          :board="board"
          :task="openTaskValue"
          @close="openTask(null)"
          @open="openTask"
          @show-on-graph="showOnGraph"
        />
      </Transition>
    </template>
  </div>
</template>
