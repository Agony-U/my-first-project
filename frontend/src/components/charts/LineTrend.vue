<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import type { EChartsOption } from 'echarts'
import type { SemesterTrend } from '@/api/stats'
import echarts from '@/utils/echarts'

const props = withDefaults(
  defineProps<{ data: SemesterTrend[]; title?: string; valueName?: string; hideTitle?: boolean }>(),
  { valueName: '平均 GPA' },
)

type ChartInstance = ReturnType<typeof echarts.init>

function buildOption(): EChartsOption {
  return {
    title: {
      show: !props.hideTitle,
      text: props.title ?? '学期 GPA 趋势',
      left: 'center',
      textStyle: { fontSize: 14, fontWeight: 600, color: '#1b2638' },
    },
    tooltip: { trigger: 'axis' },
    grid: { left: 48, right: 24, top: props.hideTitle ? 26 : 48, bottom: 40 },
    xAxis: {
      type: 'category',
      data: props.data.map((t) => t.semesterName ?? '学期' + t.semesterId),
      axisLabel: { width: 120, overflow: 'truncate', color: '#6b778c', fontSize: 12 },
      axisLine: { lineStyle: { color: '#e6ebf5' } },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      name: props.valueName,
      min: 0,
      nameTextStyle: { color: '#8b97aa', fontSize: 12 },
      axisLabel: { color: '#8b97aa', fontSize: 11 },
      splitLine: { lineStyle: { color: '#eef2f9', type: 'dashed' } },
    },
    series: [
      {
        name: props.valueName,
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 7,
        data: props.data.map((t) => t.gpa),
        itemStyle: { color: '#722ed1' },
        lineStyle: { width: 3, color: '#722ed1' },
        areaStyle: { opacity: 0.12, color: '#722ed1' },
        label: { show: true, position: 'top', color: '#4b5870', fontSize: 11 },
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

watch(() => props.hideTitle, render)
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
