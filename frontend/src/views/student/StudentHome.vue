<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { studentMe } from '@/api/stats'
import type { StudentMeStats } from '@/api/stats'
import LineTrend from '@/components/charts/LineTrend.vue'
import { useAuthStore } from '@/stores/auth'
import { formatScore } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const me = ref<StudentMeStats | null>(null)
const loading = ref(false)
let reqSeq = 0

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    const data = await studentMe()
    if (seq !== reqSeq) return
    me.value = data
  } catch {
    // 拦截器已提示；卡片显示占位
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

function rankText(rank: number | null | undefined): string {
  return rank == null ? '待统计' : '第 ' + rank + ' 名'
}

const trend = computed(() => me.value?.semesterTrend ?? [])

const entries = [
  { label: '我的成绩', path: '/student/my-grades' },
  { label: '成绩单打印', path: '/student/transcript' },
  { label: '选课中心', path: '/student/selection' },
  { label: '我的异议', path: '/student/appeals' },
]

function go(path: string) {
  void router.push(path)
}
</script>

<template>
  <div class="home" v-loading="loading">
    <el-card shadow="never">
      <h2 class="home-title">学生首页</h2>
      <p class="home-welcome">{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</p>
      <p class="home-guide">在「我的成绩」查看已发布成绩，在「成绩单」打印或下载 Excel 成绩单，对成绩有疑问可提交异议。</p>
    </el-card>

    <el-row :gutter="12" class="stat-cards">
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">平均绩点（GPA）</div>
          <div class="stat-value gpa">{{ formatScore(me?.gpa) }}</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">已获学分</div>
          <div class="stat-value">{{ formatScore(me?.earnedCredits) }}</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">班级排名</div>
          <div class="stat-value rank">{{ rankText(me?.classRank) }}</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">专业排名</div>
          <div class="stat-value rank">{{ rankText(me?.majorRank) }}</div>
        </el-card>
      </el-col>
    </el-row>

    <div class="toolbar">
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <el-button v-for="e in entries" :key="e.path" plain @click="go(e.path)">{{ e.label }}</el-button>
    </div>

    <el-card shadow="never" class="chart-card">
      <div class="chart-scroll">
        <LineTrend v-if="trend.length" :data="trend" title="我的学期 GPA 趋势" value-name="GPA" />
        <el-empty v-else description="暂无跨学期已发布成绩" :image-size="80" />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.home-title {
  margin: 0 0 8px;
  font-size: 18px;
}

.home-welcome {
  margin: 0;
  color: #606266;
}

.home-guide {
  margin: 12px 0 0;
  color: #606266;
  line-height: 1.7;
}

.stat-cards {
  margin: 12px 0;
  row-gap: 12px;
}

.stat-card {
  text-align: center;
}

.stat-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.stat-value.gpa {
  color: var(--el-color-primary);
}

.stat-value.rank {
  font-size: 20px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.chart-card :deep(.el-card__body) {
  padding: 12px;
}

/* 375px 窄屏：图表横滑，不撑破布局 */
.chart-scroll {
  overflow-x: auto;
}
</style>
