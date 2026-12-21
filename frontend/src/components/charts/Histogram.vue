<script setup lang="ts">
import type { BucketCount } from '@/api/stats'

const props = defineProps<{ data: BucketCount[]; title?: string }>()

function buildOption(): echarts.EChartsOption {
  return {
    title: { text: props.title ?? '分数分布', left: 'center', textStyle: { fontSize: 14 } },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 48, right: 24, top: 48, bottom: 40 },
    xAxis: { type: 'category', data: props.data.map((b) => b.label), name: '分数段' },
    yAxis: { type: 'value', name: '人数', minInterval: 1 },
    series: [
      {
        name: '人数',
        type: 'bar',
        data: props.data.map((b) => b.count),
        barMaxWidth: 48,
        itemStyle: { color: '#2f54eb', borderRadius: [4, 4, 0, 0] },
        label: { show: true, position: 'top' },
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
