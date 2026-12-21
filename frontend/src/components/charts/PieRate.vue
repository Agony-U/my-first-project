<script setup lang="ts">
const props = defineProps<{
  data: { name: string; value: number }[]
  title?: string
  colors?: string[]
}>()

function buildOption(): echarts.EChartsOption {
  return {
    title: { text: props.title ?? '占比', left: 'center', textStyle: { fontSize: 14 } },
    color: props.colors ?? ['#52c41a', '#f5222d', '#2f54eb', '#fa8c16', '#722ed1'],
    tooltip: { trigger: 'item', formatter: '{b}：{c}（{d}%）' },
    legend: { bottom: 0, left: 'center' },
    series: [
      {
        name: props.title ?? '占比',
        type: 'pie',
        radius: ['38%', '62%'],
        center: ['50%', '48%'],
        data: props.data.map((d) => ({ name: d.name, value: d.value })),
        label: { formatter: '{b}：{c}（{d}%）' },
        emphasis: { itemStyle: { shadowBlur: 10, shadowColor: 'rgba(0, 0, 0, 0.2)' } },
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

watch(() => props.data, render, { deep: true })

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
