<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import type { EChartsOption } from 'echarts'
import echarts from '@/utils/echarts'
const props = defineProps<{
  data: { name: string; value: number }[]
  title?: string
  colors?: string[]
  hideTitle?: boolean
}>()

type ChartInstance = ReturnType<typeof echarts.init>

function buildOption(): EChartsOption {
  return {
    title: {
      show: !props.hideTitle,
      text: props.title ?? '占比',
      left: 'center',
      textStyle: { fontSize: 14, fontWeight: 600, color: '#1b2638' },
    },
    color: props.colors ?? ['#52c41a', '#f5222d', '#2f54eb', '#fa8c16', '#722ed1'],
    tooltip: { trigger: 'item', formatter: '{b}：{c}（{d}%）' },
    legend: { bottom: 0, left: 'center', textStyle: { color: '#5a677c', fontSize: 12 } },
    series: [
      {
        name: props.title ?? '占比',
        type: 'pie',
        radius: ['42%', '64%'],
        center: ['50%', '48%'],
        data: props.data.map((d) => ({ name: d.name, value: d.value })),
        label: { formatter: '{b}：{c}（{d}%）', color: '#4b5870', fontSize: 12 },
        labelLine: { length: 12, length2: 10 },
        itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 6 },
        emphasis: { itemStyle: { shadowBlur: 10, shadowColor: 'rgba(0, 0, 0, 0.2)' } },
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

watch(() => props.data, render, { deep: true })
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
