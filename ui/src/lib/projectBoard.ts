import type { BoardHistoryPoint, BoardState, BoardSummary, BoardTask } from '@/api/types'

/**
 * Presentation of the five derived task states. Order = how a reader scans progress: finished
 * first, then what's moving, what needs the user, what can start, what's stuck. Every place a
 * state is shown uses its label next to the color - color is never the only cue.
 */
export interface StateMeta {
  state: BoardState
  label: string
  /** Fill for bars and dots. */
  fill: string
  /** Soft background for badges. */
  soft: string
  /** Text color for badges. */
  text: string
  /** Raw CSS color, for SVG strokes and Vue Flow edges. */
  css: string
}

export const STATES: StateMeta[] = [
  {
    state: 'DONE',
    label: 'Сделано',
    fill: 'bg-agent-done',
    soft: 'bg-agent-done/12',
    text: 'text-agent-done',
    css: 'var(--color-agent-done)',
  },
  {
    state: 'IN_PROGRESS',
    label: 'В работе',
    fill: 'bg-agent-in-progress',
    soft: 'bg-agent-in-progress/12',
    text: 'text-agent-in-progress',
    css: 'var(--color-agent-in-progress)',
  },
  {
    state: 'WAITING',
    label: 'Ждёт решения',
    fill: 'bg-type-feedback',
    soft: 'bg-type-feedback/12',
    text: 'text-type-feedback',
    css: 'var(--color-type-feedback)',
  },
  {
    state: 'READY',
    label: 'Можно начинать',
    fill: 'bg-accent',
    soft: 'bg-accent/12',
    text: 'text-accent',
    css: 'var(--color-accent)',
  },
  {
    state: 'BLOCKED',
    label: 'Заблокировано',
    fill: 'bg-agent-todo/45',
    soft: 'bg-agent-todo/12',
    text: 'text-muted',
    css: 'var(--color-agent-todo)',
  },
]

export const STATE_META: Record<BoardState, StateMeta> = Object.fromEntries(
  STATES.map((meta) => [meta.state, meta]),
) as Record<BoardState, StateMeta>

export interface StateSegment {
  meta: StateMeta
  count: number
  percent: number
}

/** Segments of a stacked progress bar, in {@link STATES} order, empty states dropped. */
export function segments(counts: Record<BoardState, number>, total: number): StateSegment[] {
  return STATES.map((meta) => ({
    meta,
    count: counts[meta.state],
    percent: total > 0 ? (counts[meta.state] / total) * 100 : 0,
  })).filter((segment) => segment.count > 0)
}

export function summaryCounts(summary: BoardSummary): Record<BoardState, number> {
  return {
    DONE: summary.doneTasks,
    IN_PROGRESS: summary.inProgressTasks,
    WAITING: summary.waitingTasks,
    READY: summary.readyTasks,
    BLOCKED: summary.blockedTasks,
  }
}

export function countByState(tasks: BoardTask[]): Record<BoardState, number> {
  const counts: Record<BoardState, number> = { DONE: 0, IN_PROGRESS: 0, WAITING: 0, READY: 0, BLOCKED: 0 }
  tasks.forEach((task) => counts[task.state]++)
  return counts
}

export function percent(done: number, total: number): number {
  return total > 0 ? Math.round((done / total) * 100) : 0
}

/** A link that is a URL opens; anything else (an MR ref like "!13") is shown as text. */
export function isUrl(link: string | null): link is string {
  return !!link && /^https?:\/\//i.test(link)
}

export type Measure = 'tasks' | 'points'

export interface Forecast {
  /** Average progress per day over the window. */
  ratePerDay: number
  /** What is left to do. */
  remaining: number
  /** Estimated finish date; null when there is no pace to extrapolate. */
  finish: Date | null
  windowDays: number
}

const DAY = 24 * 60 * 60 * 1000

/**
 * Linear forecast from the recent pace: done delta over the last `windowDays` (or since the first
 * point, if the history is shorter) divided by elapsed days. Deliberately simple - the board shows
 * it as an estimate, together with the pace it is based on.
 */
export function forecast(history: BoardHistoryPoint[], measure: Measure, now = new Date(), windowDays = 14): Forecast {
  const done = (point: BoardHistoryPoint) => (measure === 'tasks' ? point.doneTasks : point.donePoints)
  const total = (point: BoardHistoryPoint) => (measure === 'tasks' ? point.totalTasks : point.totalPoints)
  const last = history.at(-1)
  if (!last) {
    return { ratePerDay: 0, remaining: 0, finish: null, windowDays }
  }
  const remaining = Math.max(total(last) - done(last), 0)
  const since = now.getTime() - windowDays * DAY
  const base = history.find((point) => new Date(point.at).getTime() >= since) ?? history[0]!
  const before = [...history].reverse().find((point) => new Date(point.at).getTime() < since)
  const start = before ?? base
  const elapsedDays = Math.max((now.getTime() - new Date(start.at).getTime()) / DAY, 1)
  const ratePerDay = Math.max(done(last) - done(start), 0) / Math.min(elapsedDays, windowDays)
  const finish = remaining === 0 ? now : ratePerDay > 0 ? new Date(now.getTime() + (remaining / ratePerDay) * DAY) : null
  return { ratePerDay, remaining, finish, windowDays }
}

/** Short Russian date: "3 дек" (with the year when it isn't the current one). */
export function shortDate(date: Date | string): string {
  const value = typeof date === 'string' ? new Date(date) : date
  const sameYear = value.getFullYear() === new Date().getFullYear()
  return value.toLocaleDateString('ru-RU', { day: 'numeric', month: 'short', year: sameYear ? undefined : 'numeric' })
    .replace('.', '')
}

export interface LayoutNode {
  id: string
  layer: number
  row: number
}

/**
 * Layered left-to-right layout of a dependency DAG: a node's layer is the length of the longest
 * dependency chain behind it, so everything a node waits on sits to its left. Within a layer,
 * nodes are ordered by the average row of their dependencies (two sweeps) to keep edges short,
 * with `tieBreak` (stage order) deciding the rest.
 */
export function layeredLayout(
  ids: string[],
  depsOf: (id: string) => string[],
  tieBreak: (id: string) => number,
): Map<string, LayoutNode> {
  const present = new Set(ids)
  const deps = new Map(ids.map((id) => [id, depsOf(id).filter((dep) => present.has(dep) && dep !== id)]))
  const layer = new Map<string, number>()
  const visiting = new Set<string>()
  const depth = (id: string): number => {
    const known = layer.get(id)
    if (known !== undefined) return known
    if (visiting.has(id)) return 0
    visiting.add(id)
    const value = Math.max(-1, ...deps.get(id)!.map(depth)) + 1
    visiting.delete(id)
    layer.set(id, value)
    return value
  }
  ids.forEach(depth)

  const layers: string[][] = []
  ids.forEach((id) => (layers[layer.get(id)!] ??= []).push(id))
  const row = new Map<string, number>()
  layers.forEach((members) => {
    members.sort((a, b) => tieBreak(a) - tieBreak(b))
    members.forEach((id, index) => row.set(id, index))
  })
  for (let sweep = 0; sweep < 2; sweep++) {
    layers.forEach((members, index) => {
      if (index === 0) return
      const weight = (id: string) => {
        const parents = deps.get(id)!
        return parents.length ? parents.reduce((sum, dep) => sum + row.get(dep)!, 0) / parents.length : row.get(id)!
      }
      members.sort((a, b) => weight(a) - weight(b) || tieBreak(a) - tieBreak(b))
      members.forEach((id, position) => row.set(id, position))
    })
  }

  return new Map(ids.map((id) => [id, { id, layer: layer.get(id)!, row: row.get(id)! }]))
}

/** Every node reachable through `next`, excluding the start. */
export function reachable(start: string, next: (id: string) => string[]): Set<string> {
  const seen = new Set<string>()
  const stack = [...next(start)]
  while (stack.length) {
    const id = stack.pop()!
    if (seen.has(id)) continue
    seen.add(id)
    stack.push(...next(id))
  }
  return seen
}

/**
 * Drops edges implied by longer paths (a -> c when a -> b -> c exists), so a dependency graph
 * shows each "waits on" once instead of a fan of redundant arrows.
 */
export function transitiveReduction(ids: string[], depsOf: (id: string) => string[]): Map<string, string[]> {
  const reach = new Map<string, Set<string>>()
  const upstream = (id: string): Set<string> => {
    const known = reach.get(id)
    if (known) return known
    const set = new Set<string>()
    reach.set(id, set)
    depsOf(id).forEach((dep) => {
      set.add(dep)
      upstream(dep).forEach((further) => set.add(further))
    })
    return set
  }
  return new Map(
    ids.map((id) => {
      const deps = depsOf(id)
      return [id, deps.filter((dep) => !deps.some((other) => other !== dep && upstream(other).has(dep)))]
    }),
  )
}

const RELATIVE = new Intl.RelativeTimeFormat('ru-RU', { numeric: 'auto' })

/** "только что", "5 минут назад", "вчера", "3 дня назад". */
export function ruRelative(iso: string, now = Date.now()): string {
  const seconds = (new Date(iso).getTime() - now) / 1000
  const abs = Math.abs(seconds)
  if (abs < 45) return 'только что'
  if (abs < 3600) return RELATIVE.format(Math.round(seconds / 60), 'minute')
  if (abs < 86400) return RELATIVE.format(Math.round(seconds / 3600), 'hour')
  if (abs < 86400 * 30) return RELATIVE.format(Math.round(seconds / 86400), 'day')
  return shortDate(iso)
}
