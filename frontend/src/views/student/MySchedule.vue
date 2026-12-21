<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { schedule } from '@/api/enrollment'
import type { ScheduleItem, ScheduleView } from '@/api/enrollment'
import { DAY_OF_WEEK_LABELS } from '@/api/teachingClass'
import { formatWeeks } from '@/utils/format'

const data = ref<ScheduleView | null>(null)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    data.value = await schedule()
  } catch {
    // 错误提示已由 http 拦截器统一弹出
  } finally {
    loading.value = false
  }
}
onMounted(load)

const items = computed<ScheduleItem[]>(() => data.value?.items ?? [])

// 课程卡片配色：同一课程名哈希取模 → 同色；浅底深字保证可读
const PALETTE = [
  '#dbeafe', '#dcfce7', '#fef9c3', '#fce7f3', '#ede9fe',
  '#cffafe', '#ffedd5', '#e0e7ff', '#d1fae5', '#fee2e2',
]
function colorOf(courseName: string): string {
  let hash = 0
  for (let i = 0; i < courseName.length; i++) {
    hash = (hash + courseName.charCodeAt(i)) % PALETTE.length
  }
  return PALETTE[hash]
}

// 网格定位：第 1 行为表头、第 1 列为节次；课程按 dayOfWeek/startSection-endSection 跨行合并
function cardStyle(item: ScheduleItem): Record<string, string> {
  return {
    gridColumn: String(item.dayOfWeek + 1),
    gridRow: `${item.startSection + 1} / ${item.endSection + 2}`,
    backgroundColor: colorOf(item.courseName),
  }
}

function cardTitle(item: ScheduleItem): string {
  return `${item.courseName}｜${item.teacherName}｜${item.location}｜${formatWeeks(item.weeks)}`
}
</script>

<template>
  <div v-loading="loading" class="schedule-page">
    <div class="page-head">
      <h2 class="page-title">我的课表</h2>
      <el-tag v-if="data?.semesterName" type="primary">{{ data.semesterName }}</el-tag>
    </div>

    <el-empty v-if="!loading && items.length === 0" description="当前学期暂无课程" />
    <div v-else class="grid-scroll">
      <div class="schedule-grid">
        <div class="grid-head corner">节次</div>
        <div
          v-for="d in 7"
          :key="'head-' + d"
          class="grid-head"
          :style="{ gridColumn: d + 1, gridRow: 1 }"
        >{{ DAY_OF_WEEK_LABELS[d - 1] }}</div>
        <div
          v-for="s in 12"
          :key="'side-' + s"
          class="grid-side"
          :style="{ gridColumn: 1, gridRow: s + 1 }"
        >第{{ s }}节</div>
        <template v-for="d in 7" :key="'cells-' + d">
          <div
            v-for="s in 12"
            :key="d + '-' + s"
            class="grid-cell"
            :style="{ gridColumn: d + 1, gridRow: s + 1 }"
          ></div>
        </template>
        <div
          v-for="item in items"
          :key="item.enrollmentId"
          class="course-card"
          :style="cardStyle(item)"
          :title="cardTitle(item)"
        >
          <div class="course-name">{{ item.courseName }}</div>
          <div class="course-meta">{{ item.teacherName }}</div>
          <div class="course-meta">{{ item.location }}</div>
          <div class="course-meta">{{ formatWeeks(item.weeks) }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.page-title {
  margin: 0;
  font-size: 18px;
}

/* 小屏横向滚动：网格保持最小宽度，不压缩列 */
.grid-scroll {
  overflow-x: auto;
}

.schedule-grid {
  display: grid;
  grid-template-columns: 64px repeat(7, minmax(112px, 1fr));
  grid-template-rows: 40px repeat(12, minmax(84px, auto));
  min-width: 880px;
  border-top: 1px solid var(--el-border-color-lighter);
  border-left: 1px solid var(--el-border-color-lighter);
}

.grid-head,
.grid-side {
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 13px;
  background: var(--el-fill-color-light);
  border-right: 1px solid var(--el-border-color-lighter);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.grid-cell {
  background: var(--el-bg-color);
  border-right: 1px solid var(--el-border-color-lighter);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.course-card {
  position: relative;
  z-index: 1;
  margin: 2px;
  padding: 5px 8px;
  border-radius: 6px;
  overflow: hidden;
  color: #1f2937;
  font-size: 12px;
  line-height: 1.4;
}

.course-name {
  font-weight: 600;
  font-size: 13px;
}

.course-meta {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
