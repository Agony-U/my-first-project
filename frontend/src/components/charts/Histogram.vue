<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import type { EChartsOption } from 'echarts'
import type { BucketCount } from '@/api/stats'
import echarts from '@/utils/echarts'

const props = defineProps<{ data: BucketCount[]; title?: string; hideTitle?: boolean }>()

type ChartInstance = ReturnType<typeof echarts.init>

function buildOption(): EChartsOption {
  return {
    title: {
      show: !props.hideTitle,
      text: props.title ?? '分数分布',
      left: 'center',
      textStyle: { fontSize: 14, fontWeight: 600, color: '#1b2638' },
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(47, 84, 235, 0.05)' } },
    },
    grid: { left: 48, right: 24, top: props.hideTitle ? 26 : 48, bottom: 40 },
    xAxis: {
      type: 'category',
      data: props.data.map((b) => b.label),
      name: '分数段',
      nameTextStyle: { color: '#8b97aa', fontSize: 12 },
      axisLabel: { color: '#6b778c', fontSize: 12 },
      axisLine: { lineStyle: { color: '#e6ebf5' } },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      name: '人数',
      minInterval: 1,
      nameTextStyle: { color: '#8b97aa', fontSize: 12 },
      axisLabel: { color: '#8b97aa', fontSize: 11 },
      splitLine: { lineStyle: { color: '#eef2f9', type: 'dashed' } },
    },
    series: [
      {
        name: '人数',
        type: 'bar',
        data: props.data.map((b) => b.count),
        barMaxWidth: 48,
        itemStyle: {
          color: '#2f54eb',
          borderRadius: [6, 6, 0, 0],
          shadowBlur: 6,
          shadowColor: 'rgba(47, 84, 235, 0.18)',
        },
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
