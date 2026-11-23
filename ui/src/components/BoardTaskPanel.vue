<script setup lang="ts">
import { computed } from 'vue'

import type { BoardTask, ProjectBoard } from '@/api/types'
import AppIcon from '@/components/AppIcon.vue'
import MarkdownBody from '@/components/MarkdownBody.vue'
import { isUrl, shortDate } from '@/lib/projectBoard'

import BoardStateBadge from './BoardStateBadge.vue'

/** Side panel with one task: what it is, what it waits on, what waits on it. */
const props = defineProps<{ board: ProjectBoard; task: BoardTask }>()
const emit = defineEmits<{ close: []; open: [key: string]; showOnGraph: [task: BoardTask] }>()

const byKey = computed(() => new Map(props.board.tasks.map((task) => [task.key, task])))
const group = computed(() => props.board.groups.find((candidate) => candidate.key === props.task.group))
const stage = computed(() => props.board.stages.find((candidate) => candidate.key === props.task.stage))
const deps = computed(() => props.task.dependsOn.map((key) => byKey.value.get(key)!).filter(Boolean))
const openDeps = computed(() => deps.value.filter((dep) => dep.state !== 'DONE'))
const blocking = computed(() => props.task.blocking.map((key) => byKey.value.get(key)!).filter(Boolean))
</script>

<template>
  <aside
    class="fixed inset-y-0 right-0 z-40 flex w-full max-w-[440px] flex-col border-l border-border bg-panel shadow-panel"
    aria-label="Задача"
  >
    <header class="flex items-start gap-3 border-b border-border px-5 py-4">
      <div class="flex min-w-0 flex-1 flex-col gap-1.5">
        <div class="flex flex-wrap items-center gap-2">
          <span class="font-mono text-[11.5px] text-faint">{{ task.key }}</span>
          <BoardStateBadge :state="task.state" />
        </div>
        <h2 class="text-[16px] leading-snug font-semibold text-content">{{ task.title }}</h2>
      </div>
      <button
        type="button"
        class="-mr-1 shrink-0 rounded-lg p-1.5 text-muted transition hover:bg-elevated hover:text-content"
        title="Закрыть"
        @click="emit('close')"
      >
        <AppIcon name="close" class="size-4" />
      </button>
    </header>

    <div class="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto px-5 py-4">
      <dl class="grid grid-cols-2 gap-x-4 gap-y-3 text-[12.5px]">
        <div v-if="stage">
          <dt class="text-faint">Этап</dt>
          <dd class="mt-0.5 text-content">{{ stage.title }}</dd>
        </div>
        <div v-if="group">
          <dt class="text-faint">Блок</dt>
          <dd class="mt-0.5 text-content">{{ group.title }}</dd>
        </div>
        <div>
          <dt class="text-faint">Размер</dt>
          <dd class="mt-0.5 text-content tabular-nums">{{ task.size ?? 'S' }} · {{ task.points }} оч.</dd>
        </div>
        <div v-if="task.doneAt">
          <dt class="text-faint">Сделано</dt>
          <dd class="mt-0.5 text-content">{{ shortDate(task.doneAt) }}</dd>
        </div>
        <div v-if="task.link" class="col-span-2">
          <dt class="text-faint">Ссылка</dt>
          <dd class="mt-0.5 truncate">
            <a v-if="isUrl(task.link)" :href="task.link" target="_blank" rel="noopener" class="text-accent hover:underline">
              {{ task.link }}
            </a>
            <span v-else class="font-mono text-content">{{ task.link }}</span>
          </dd>
        </div>
      </dl>

      <div
        v-if="task.note"
        class="rounded-xl border px-3.5 py-2.5 text-[12.5px] leading-relaxed"
        :class="task.state === 'WAITING' ? 'border-type-feedback/40 bg-type-feedback/8 text-content' : 'border-border bg-elevated/50 text-content'"
      >
        <p v-if="task.state === 'WAITING'" class="mb-1 text-[11px] font-semibold tracking-wide text-type-feedback uppercase">
          Нужно твоё решение
        </p>
        {{ task.note }}
      </div>

      <MarkdownBody v-if="task.description" :content="task.description" class="text-[13px]" />

      <section>
        <h3 class="mb-2 flex items-center justify-between text-[11.5px] font-semibold tracking-wide text-muted uppercase">
          Зависит от
          <span class="font-normal normal-case tabular-nums">
            {{ deps.length ? `${deps.length - openDeps.length} из ${deps.length} готово` : 'ни от чего' }}
          </span>
        </h3>
        <ul v-if="deps.length" class="flex flex-col gap-1">
          <li v-for="dep in deps" :key="dep.key">
            <button
              type="button"
              class="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left transition hover:bg-elevated"
              @click="emit('open', dep.key)"
            >
              <BoardStateBadge :state="dep.state" size="sm" />
              <span class="min-w-0 flex-1 truncate text-[12.5px] text-content">{{ dep.title }}</span>
            </button>
          </li>
        </ul>
      </section>

      <section>
        <h3 class="mb-2 flex items-center justify-between text-[11.5px] font-semibold tracking-wide text-muted uppercase">
          Ждут эту задачу
          <span class="font-normal normal-case tabular-nums">
            <template v-if="task.unblocks">разблокирует сразу: {{ task.unblocks }}</template>
            <template v-else-if="!blocking.length">никто</template>
          </span>
        </h3>
        <ul v-if="blocking.length" class="flex flex-col gap-1">
          <li v-for="dependent in blocking" :key="dependent.key">
            <button
              type="button"
              class="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left transition hover:bg-elevated"
              @click="emit('open', dependent.key)"
            >
              <BoardStateBadge :state="dependent.state" size="sm" />
              <span class="min-w-0 flex-1 truncate text-[12.5px] text-content">{{ dependent.title }}</span>
            </button>
          </li>
        </ul>
      </section>
    </div>

    <footer class="border-t border-border px-5 py-3">
      <button
        type="button"
        class="inline-flex items-center gap-2 rounded-lg border border-border bg-bg px-3 py-1.5 text-[12.5px] text-content transition hover:border-accent/40 hover:text-accent"
        @click="emit('showOnGraph', task)"
      >
        <AppIcon name="graph" class="size-3.5" />
        Показать на графе зависимостей
      </button>
    </footer>
  </aside>
</template>
