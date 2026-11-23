<script setup lang="ts">
import '@vue-flow/core/dist/style.css'

import { MarkerType, VueFlow, useVueFlow, type Edge, type Node } from '@vue-flow/core'
import { computed, nextTick, watch } from 'vue'

import type { BoardGroup, BoardTask, ProjectBoard } from '@/api/types'
import AppIcon from '@/components/AppIcon.vue'
import { STATES, layeredLayout, reachable, transitiveReduction } from '@/lib/projectBoard'

import BoardGraphNode, { type BoardNodeData } from './BoardGraphNode.vue'

/**
 * Dependency graph of the board, left to right: everything a node waits on sits to its left.
 * `groups` mode draws workstreams; `tasks` mode draws the tasks of one stage or group plus, dashed,
 * the outside tasks they wait on. Selecting a node highlights its whole chain - what it waits on
 * and what waits on it - and dims the rest.
 */
const props = defineProps<{
  board: ProjectBoard
  mode: 'groups' | 'tasks'
  /** tasks mode: 'stage:<key>' or 'group:<key>'; null = every task. */
  scope: string | null
  selected: string | null
}>()

const emit = defineEmits<{ select: [id: string | null] }>()

const flowId = `board-graph-${Math.random().toString(36).slice(2)}`
const { fitView, setCenter, zoomIn, zoomOut } = useVueFlow(flowId)

const stageIndex = computed(() => new Map(props.board.stages.map((stage, index) => [stage.key, index])))
const groupByKey = computed(() => new Map(props.board.groups.map((group) => [group.key, group])))
const taskByKey = computed(() => new Map(props.board.tasks.map((task) => [task.key, task])))

const NODE_W = 232
const GAP_X = 72
const ROW_GROUP = 112
const ROW_TASK = 96

interface GraphModel {
  ids: string[]
  external: Set<string>
  deps: (id: string) => string[]
  dependents: (id: string) => string[]
  node: (id: string) => Omit<BoardNodeData, 'dimmed' | 'selected' | 'external'>
  tie: (id: string) => number
  rowHeight: number
}

const model = computed<GraphModel>(() => {
  if (props.mode === 'groups') {
    const dependents = new Map<string, string[]>()
    props.board.groups.forEach((group) =>
      group.dependsOnGroups.forEach((dep) => (dependents.get(dep) ?? dependents.set(dep, []).get(dep)!).push(group.key)),
    )
    return {
      ids: props.board.groups.map((group) => group.key),
      external: new Set(),
      deps: (id) => groupByKey.value.get(id)?.dependsOnGroups ?? [],
      dependents: (id) => dependents.get(id) ?? [],
      node: (id) => {
        const group = groupByKey.value.get(id) as BoardGroup
        const stage = props.board.stages.find((candidate) => candidate.key === group.stage)
        return { kind: 'group', title: group.title, caption: stage ? stage.title : group.key, state: group.state, counts: group.counts }
      },
      tie: (id) => stageIndex.value.get(groupByKey.value.get(id)?.stage ?? '') ?? 99,
      rowHeight: ROW_GROUP,
    }
  }

  const [kind, key] = props.scope ? (props.scope.split(/:(.*)/s) as [string, string]) : ['all', '']
  const inScope = (task: BoardTask) =>
    kind === 'stage' ? task.stage === key : kind === 'group' ? task.group === key : true
  const shown = props.board.tasks.filter(inScope)
  const shownKeys = new Set(shown.map((task) => task.key))
  const external = new Set<string>()
  shown.forEach((task) => task.dependsOn.forEach((dep) => !shownKeys.has(dep) && external.add(dep)))
  const ids = [...external, ...shown.map((task) => task.key)]
  const present = new Set(ids)
  return {
    ids,
    external,
    // An outside task is only context: draw its edges into the shown tasks, not its own chain.
    deps: (id) => (external.has(id) ? [] : (taskByKey.value.get(id)?.dependsOn ?? [])).filter((dep) => present.has(dep)),
    dependents: (id) => (taskByKey.value.get(id)?.blocking ?? []).filter((dep) => present.has(dep) && !external.has(dep)),
    node: (id) => {
      const task = taskByKey.value.get(id) as BoardTask
      const group = task.group ? groupByKey.value.get(task.group)?.title : null
      return { kind: 'task', title: task.title, caption: group ? `${task.key} · ${group}` : task.key, state: task.state }
    },
    tie: (id) => {
      const task = taskByKey.value.get(id)
      return (stageIndex.value.get(task?.stage ?? '') ?? 99) * 1000 + props.board.groups.findIndex((g) => g.key === task?.group)
    },
    rowHeight: ROW_TASK,
  }
})

const chain = computed(() => {
  const selected = props.selected
  if (!selected || !model.value.ids.includes(selected)) return null
  const up = reachable(selected, model.value.deps)
  const down = reachable(selected, model.value.dependents)
  return new Set([selected, ...up, ...down])
})

const layout = computed(() => layeredLayout(model.value.ids, model.value.deps, model.value.tie))

/** Edges actually drawn: redundant "a waits on c" arrows implied by a -> b -> c are left out. */
const drawnDeps = computed(() => transitiveReduction(model.value.ids, model.value.deps))

const nodes = computed<Node<BoardNodeData>[]>(() =>
  model.value.ids.map((id) => {
    const place = layout.value.get(id)!
    return {
      id,
      type: 'board',
      position: { x: place.layer * (NODE_W + GAP_X), y: place.row * model.value.rowHeight },
      draggable: false,
      connectable: false,
      data: {
        ...model.value.node(id),
        external: model.value.external.has(id),
        dimmed: chain.value ? !chain.value.has(id) : false,
        selected: id === props.selected,
      },
    }
  }),
)

const edges = computed<Edge[]>(() =>
  model.value.ids.flatMap((id) =>
    (drawnDeps.value.get(id) ?? []).map((dep) => {
      const onChain = chain.value ? chain.value.has(id) && chain.value.has(dep) : false
      const depDone =
        props.mode === 'groups'
          ? groupByKey.value.get(dep)?.state === 'DONE'
          : taskByKey.value.get(dep)?.state === 'DONE'
      const color = onChain ? 'var(--color-accent)' : depDone ? 'var(--color-agent-done)' : 'var(--color-border-strong)'
      return {
        id: `${dep}->${id}`,
        source: dep,
        target: id,
        type: 'smoothstep',
        animated: onChain && !depDone,
        style: {
          stroke: color,
          strokeWidth: onChain ? 2 : 1.5,
          opacity: chain.value && !onChain ? 0.12 : depDone && !onChain ? 0.45 : 1,
        },
        markerEnd: { type: MarkerType.ArrowClosed, color, width: 14, height: 14 },
      }
    }),
  ),
)

/**
 * Where the camera starts: the selected node, else the stage the work is in now (groups mode), else
 * everything - but never zoomed out past readability; the rest is a pan away.
 */
function focus(duration = 250) {
  let ids: string[] | null = null
  let zoom = 0.9
  if (props.selected && model.value.ids.includes(props.selected)) {
    ids = [props.selected, ...model.value.deps(props.selected), ...model.value.dependents(props.selected)]
    zoom = 0.85
  } else if (props.mode === 'groups') {
    // The stage the work is in now - the first with unfinished tasks, as in the board summary.
    const current = props.board.stages.find((stage) =>
      props.board.tasks.some((task) => task.stage === stage.key && task.state !== 'DONE'),
    )
    const members = props.board.groups.filter((group) => group.stage === current?.key).map((group) => group.key)
    if (members.length) ids = members
  }
  if (!ids) {
    fitView({ padding: 0.12, duration, minZoom: 0.6, maxZoom: 1 })
    return
  }
  // Center on the chosen nodes at a readable zoom; the rest of the graph is a pan away.
  const places = ids.map((id) => nodes.value.find((node) => node.id === id)!.position)
  const minX = Math.min(...places.map((p) => p.x))
  const maxX = Math.max(...places.map((p) => p.x)) + NODE_W
  const minY = Math.min(...places.map((p) => p.y))
  const maxY = Math.max(...places.map((p) => p.y)) + model.value.rowHeight
  setCenter((minX + maxX) / 2, (minY + maxY) / 2, { zoom, duration })
}

/** Vue Flow measures the pane a tick after the nodes render. */
function focusSoon() {
  setTimeout(() => focus(0), 60)
}

// Refocus when what is drawn changes - the scope only matters in tasks mode.
watch(
  () => (props.mode === 'tasks' ? `tasks|${props.scope}` : 'groups'),
  async () => {
    await nextTick()
    setTimeout(() => focus(), 30)
  },
)
</script>

<template>
  <div class="relative h-full min-h-[520px] overflow-hidden rounded-2xl border border-border bg-bg">
    <VueFlow
      :id="flowId"
      :nodes="nodes"
      :edges="edges"
      :node-types="{ board: BoardGraphNode as any }"
      :nodes-draggable="false"
      :nodes-connectable="false"
      :elements-selectable="false"
      :min-zoom="0.15"
      :max-zoom="1.5"
      class="h-full"
      @node-click="({ node }) => emit('select', node.id === selected ? null : node.id)"
      @pane-click="emit('select', null)"
      @nodes-initialized="focusSoon"
    />

    <div class="pl-controls">
      <button type="button" class="pl-control" title="Приблизить" @click="zoomIn()"><AppIcon name="plus" class="size-3.5" /></button>
      <button type="button" class="pl-control" title="Отдалить" @click="zoomOut()"><AppIcon name="minus" class="size-3.5" /></button>
      <button type="button" class="pl-control" title="Показать всё" @click="fitView({ duration: 300, padding: 0.1 })">
        <AppIcon name="fit" class="size-3.5" />
      </button>
    </div>

    <div class="pointer-events-none absolute top-3 right-3 flex flex-wrap justify-end gap-x-3 gap-y-1 rounded-lg border border-border bg-panel/90 px-3 py-1.5 text-[11px] text-muted backdrop-blur">
      <span v-for="meta in STATES" :key="meta.state" class="inline-flex items-center gap-1.5">
        <span class="size-2 rounded-full" :class="meta.fill" />
        {{ meta.label }}
      </span>
    </div>
  </div>
</template>
