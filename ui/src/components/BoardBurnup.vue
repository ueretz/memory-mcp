<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

import type { BoardHistoryPoint } from '@/api/types'
import { forecast, shortDate, type Measure } from '@/lib/projectBoard'

/**
 * Burn-up: done (filled step line) against scope (thin step line), plus a dashed linear forecast
 * from today to the scope line at the recent pace. One y-axis, in tasks or points.
 */
const props = defineProps<{ history: BoardHistoryPoint[]; measure: Measure }>()

/** Drawn at the container's real width, so 11px text stays 11px at any size. */
const container = ref<HTMLElement | null>(null)
const width = ref(800)
let observer: ResizeObserver | null = null
onMounted(() => {
  observer = new ResizeObserver(([entry]) => {
    if (entry) width.value = Math.max(320, Math.round(entry.contentRect.width))
  })
  if (container.value) observer.observe(container.value)
})
onBeforeUnmount(() => observer?.disconnect())
const H = 280
const PAD = { top: 16, right: 20, bottom: 28, left: 44 }
const DAY = 24 * 60 * 60 * 1000

const done = (point: BoardHistoryPoint) => (props.measure === 'tasks' ? point.doneTasks : point.donePoints)
const total = (point: BoardHistoryPoint) => (props.measure === 'tasks' ? point.totalTasks : point.totalPoints)

const now = new Date()
const plan = computed(() => forecast(props.history, props.measure, now))

const domain = computed(() => {
  const times = props.history.map((point) => new Date(point.at).getTime())
  const start = Math.min(...times, now.getTime() - 7 * DAY)
  let end = Math.max(...times, now.getTime())
  const finish = plan.value.finish?.getTime()
  if (finish && finish > end && finish - now.getTime() < 365 * DAY) end = finish
  end += (end - start) * 0.03
  const yMax = Math.max(1, ...props.history.map(total))
  return { start, end, yMax: niceCeil(yMax) }
})

function niceCeil(value: number): number {
  const magnitude = 10 ** Math.floor(Math.log10(value))
  const step = [1, 2, 2.5, 5, 10].find((candidate) => candidate * magnitude >= value / 4)! * magnitude
  return Math.ceil(value / step) * step
}

const x = (time: number) =>
  PAD.left + ((time - domain.value.start) / (domain.value.end - domain.value.start)) * (width.value - PAD.left - PAD.right)
const y = (value: number) => H - PAD.bottom - (value / domain.value.yMax) * (H - PAD.top - PAD.bottom)

/** Step-after path: progress changes at discrete events and holds until the next one. */
function stepPath(value: (point: BoardHistoryPoint) => number): string {
  if (!props.history.length) return ''
  let path = ''
  props.history.forEach((point, index) => {
    const px = x(new Date(point.at).getTime())
    const py = y(value(point))
    if (index === 0) path += `M${px},${py}`
    else path += `H${px}V${py}`
  })
  return path + `H${x(now.getTime())}`
}

const donePath = computed(() => stepPath(done))
const scopePath = computed(() => stepPath(total))
const doneArea = computed(() => {
  if (!props.history.length) return ''
  const first = x(new Date(props.history[0]!.at).getTime())
  return `${donePath.value}V${y(0)}H${first}Z`
})

const forecastLine = computed(() => {
  const last = props.history.at(-1)
  const finish = plan.value.finish
  if (!last || !finish || plan.value.remaining === 0) return null
  return {
    x1: x(now.getTime()),
    y1: y(done(last)),
    x2: x(Math.min(finish.getTime(), domain.value.end)),
    y2: y(total(last)),
    finish,
  }
})

const yTicks = computed(() => [0, 0.25, 0.5, 0.75, 1].map((share) => Math.round(domain.value.yMax * share)))
const xTicks = computed(() => {
  const count = 6
  const span = domain.value.end - domain.value.start
  return Array.from({ length: count }, (_, index) => domain.value.start + (span * (index + 0.5)) / count)
})

const hover = ref<number | null>(null)
const hovered = computed(() => (hover.value === null ? null : props.history[hover.value] ?? null))

function onMove(event: MouseEvent) {
  const svg = event.currentTarget as SVGSVGElement
  const box = svg.getBoundingClientRect()
  const px = ((event.clientX - box.left) / box.width) * width.value
  let best = 0
  let bestDistance = Infinity
  props.history.forEach((point, index) => {
    const distance = Math.abs(x(new Date(point.at).getTime()) - px)
    if (distance < bestDistance) {
      best = index
      bestDistance = distance
    }
  })
  hover.value = props.history.length ? best : null
}

const unit = computed(() => (props.measure === 'tasks' ? 'задач' : 'очков'))
</script>

<template>
  <div class="flex flex-col gap-3">
    <div class="flex flex-wrap items-center gap-x-5 gap-y-1 text-[12px] text-muted">
      <span class="inline-flex items-center gap-1.5">
        <span class="h-0.5 w-4 rounded-full bg-agent-done" />
        Сделано
      </span>
      <span class="inline-flex items-center gap-1.5">
        <span class="h-0.5 w-4 rounded-full bg-faint" />
        Объём работ
      </span>
      <span v-if="forecastLine" class="inline-flex items-center gap-1.5">
        <span class="w-4 border-t-2 border-dashed border-accent" />
        Прогноз по текущему темпу
      </span>
    </div>

    <div ref="container" class="relative">
      <svg
        :viewBox="`0 0 ${width} ${H}`"
        class="block overflow-visible"
        :width="width"
        :height="H"
        role="img"
        :aria-label="`Сделано ${history.at(-1) ? done(history.at(-1)!) : 0} из ${history.at(-1) ? total(history.at(-1)!) : 0} ${unit}`"
        @mousemove="onMove"
        @mouseleave="hover = null"
      >
        <g class="text-faint">
          <line
            v-for="tick in yTicks"
            :key="`y${tick}`"
            :x1="PAD.left"
            :x2="width - PAD.right"
            :y1="y(tick)"
            :y2="y(tick)"
            stroke="var(--color-border)"
            stroke-width="1"
          />
          <text
            v-for="tick in yTicks"
            :key="`yl${tick}`"
            :x="PAD.left - 8"
            :y="y(tick) + 4"
            text-anchor="end"
            class="fill-current text-[11px] tabular-nums"
          >
            {{ tick }}
          </text>
          <text
            v-for="tick in xTicks"
            :key="`x${tick}`"
            :x="x(tick)"
            :y="H - 8"
            text-anchor="middle"
            class="fill-current text-[11px]"
          >
            {{ shortDate(new Date(tick)) }}
          </text>
        </g>

        <line
          :x1="x(now.getTime())"
          :x2="x(now.getTime())"
          :y1="PAD.top"
          :y2="H - PAD.bottom"
          stroke="var(--color-border-strong)"
          stroke-dasharray="2 3"
        />
        <text :x="x(now.getTime()) + 4" :y="PAD.top + 8" class="fill-current text-[11px] text-muted">сегодня</text>

        <path :d="doneArea" fill="var(--color-agent-done)" fill-opacity="0.1" />
        <path :d="scopePath" fill="none" stroke="var(--color-faint)" stroke-width="1.5" />
        <path :d="donePath" fill="none" stroke="var(--color-agent-done)" stroke-width="2" stroke-linejoin="round" />

        <template v-if="forecastLine">
          <line
            :x1="forecastLine.x1"
            :y1="forecastLine.y1"
            :x2="forecastLine.x2"
            :y2="forecastLine.y2"
            stroke="var(--color-accent)"
            stroke-width="2"
            stroke-dasharray="6 5"
          />
          <circle :cx="forecastLine.x2" :cy="forecastLine.y2" r="4" fill="var(--color-accent)" stroke="var(--color-panel)" stroke-width="2" />
          <text
            :x="forecastLine.x2 - 6"
            :y="forecastLine.y2 - 10"
            text-anchor="end"
            class="fill-current text-[11.5px] font-medium text-content"
          >
            ~{{ shortDate(forecastLine.finish) }}
          </text>
        </template>

        <template v-if="hovered">
          <line
            :x1="x(new Date(hovered.at).getTime())"
            :x2="x(new Date(hovered.at).getTime())"
            :y1="PAD.top"
            :y2="H - PAD.bottom"
            stroke="var(--color-border-strong)"
          />
          <circle
            :cx="x(new Date(hovered.at).getTime())"
            :cy="y(done(hovered))"
            r="4.5"
            fill="var(--color-agent-done)"
            stroke="var(--color-panel)"
            stroke-width="2"
          />
        </template>
      </svg>

      <div
        v-if="hovered"
        class="pointer-events-none absolute top-2 z-10 min-w-40 rounded-lg border border-border bg-panel px-3 py-2 text-[12px] shadow-panel"
        :style="{
          left: `${(x(new Date(hovered.at).getTime()) / width) * 100}%`,
          transform: x(new Date(hovered.at).getTime()) > width * 0.6 ? 'translateX(calc(-100% - 12px))' : 'translateX(12px)',
        }"
      >
        <p class="font-medium text-content">{{ shortDate(hovered.at) }}</p>
        <p class="mt-1 text-muted tabular-nums">
          Сделано <span class="font-medium text-content">{{ done(hovered) }}</span> из {{ total(hovered) }} {{ unit }}
        </p>
        <p v-if="hovered.note" class="mt-0.5 truncate text-faint">{{ hovered.note }}</p>
      </div>
    </div>
  </div>
</template>
