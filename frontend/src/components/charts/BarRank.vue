<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import type { EChartsOption } from 'echarts'
import echarts from '@/utils/echarts'
const props = defineProps<{
  items: { name: string; value: number }[]
  title?: string
  valueName?: string
  hideTitle?: boolean
}>()

type ChartInstance = ReturnType<typeof echarts.init>

function buildOption(): EChartsOption {
  const valueName = props.valueName ?? '数值'
  return {
    title: {
      show: !props.hideTitle,
      text: props.title ?? '排名',
      left: 'center',
      textStyle: { fontSize: 14, fontWeight: 600, color: '#1b2638' },
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(47, 84, 235, 0.05)' } },
    },
    grid: { left: 120, right: 48, top: props.hideTitle ? 20 : 48, bottom: 40 },
    xAxis: {
      type: 'value',
      name: valueName,
      nameTextStyle: { color: '#8b97aa', fontSize: 12 },
      axisLabel: { color: '#8b97aa', fontSize: 11 },
      splitLine: { lineStyle: { color: '#eef2f9', type: 'dashed' } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: props.items.map((i) => i.name),
      axisLabel: { width: 104, overflow: 'truncate', color: '#4b5870', fontSize: 12 },
      axisLine: { show: false },
      axisTick: { show: false },
    },
    series: [
      {
        name: valueName,
        type: 'bar',
        data: props.items.map((i) => i.value),
        barMaxWidth: 24,
        itemStyle: {
          color: '#2f54eb',
          borderRadius: [0, 5, 5, 0],
          shadowBlur: 6,
          shadowColor: 'rgba(47, 84, 235, 0.18)',
        },
        label: { show: true, position: 'right', color: '#4b5870', fontSize: 11 },
      },
    ],
  }
}

const el = ref<HTMLDivElement | null>(null)
let chart: ChartInstance | null = null
let observer: ResizeObserver | null = null

function render() {
  chart?.setOption(buildOption(), true)
}

function onResize() {
  chart?.resize()
}

watch(() => props.items, render, { deep: true })
watch(() => props.hideTitle, render)

onMounted(() => {
  if (!el.value) {
    return
  }
  chart = echarts.init(el.value)
  render()
  window.addEventListener('resize', onResize)
  observer = new ResizeObserver(onResize)
  observer.observe(el.value)
})

onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  observer?.disconnect()
  observer = null
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div ref="el" class="chart-box"></div>
</template>

<style scoped>
.chart-box {
  width: 100%;
  height: 320px;
  min-width: 280px;
}
</style>
