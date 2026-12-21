<script setup lang="ts">
import type { SemesterTrend } from '@/api/stats'

const props = defineProps<{ data: SemesterTrend[]; title?: string }>()

function buildOption(): echarts.EChartsOption {
  return {
    title: { text: props.title ?? '学期 GPA 趋势', left: 'center', textStyle: { fontSize: 14 } },
    tooltip: { trigger: 'axis' },
    grid: { left: 48, right: 24, top: 48, bottom: 40 },
    xAxis: {
      type: 'category',
      data: props.data.map((t) => t.semesterName ?? '学期' + t.semesterId),
      axisLabel: { width: 120, overflow: 'truncate' },
    },
    yAxis: { type: 'value', name: '平均 GPA', min: 0 },
    series: [
      {
        name: '平均 GPA',
        type: 'line',
        smooth: true,
        data: props.data.map((t) => t.gpa),
        itemStyle: { color: '#722ed1' },
        areaStyle: { opacity: 0.12 },
        label: { show: true, position: 'top' },
      },
    ],
  }
}

watch(() => props.data, render, { deep: true })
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