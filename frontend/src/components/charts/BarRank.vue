<script setup lang="ts">
const props = defineProps<{
  items: { name: string; value: number }[]
  title?: string
  valueName?: string
}>()

function buildOption(): echarts.EChartsOption {
  const valueName = props.valueName ?? '数值'
  return {
    title: { text: props.title ?? '排名', left: 'center', textStyle: { fontSize: 14 } },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 120, right: 48, top: 48, bottom: 40 },
    xAxis: { type: 'value', name: valueName },
    yAxis: {
      type: 'category',
      inverse: true,
      data: props.items.map((i) => i.name),
      axisLabel: { width: 104, overflow: 'truncate' },
    },
    series: [
      {
        name: valueName,
        type: 'bar',
        data: props.items.map((i) => i.value),
        barMaxWidth: 24,
        itemStyle: { color: '#13c2c2', borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right' },
      },
    ],
  }
}

import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'

const el = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null
let observer: ResizeObserver | null = null

function render() {
  chart?.setOption(buildOption(), true)
}

function onResize() {
  chart?.resize()
}

watch(() => props.items, render, { deep: true })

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
