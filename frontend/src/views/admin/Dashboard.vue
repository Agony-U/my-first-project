<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import {
  overview as overviewApi,
  byDepartment,
  byClass,
  semesterTrend as trendApi,
} from '@/api/stats'
import type { OverviewStats, DepartmentStats, BucketCount, SemesterTrend } from '@/api/stats'
import { list as classList } from '@/api/class'
import Histogram from '@/components/charts/Histogram.vue'
import BarRank from '@/components/charts/BarRank.vue'
import PieRate from '@/components/charts/PieRate.vue'
import LineTrend from '@/components/charts/LineTrend.vue'

const router = useRouter()
const loading = ref(false)
const overviewData = ref<OverviewStats | null>(null)
const departments = ref<DepartmentStats[]>([])
const trend = ref<SemesterTrend[]>([])
const distribution = ref<BucketCount[]>([])
const BUCKET_LABELS = ['<60', '60-69', '70-79', '80-89', '90-100']
let reqSeq = 0

interface StatCard {
  label: string
  value: number | undefined
  icon: string
  color: string
}

const cards = computed<StatCard[]>(() => {
  const o = overviewData.value
  return [
    { label: '学生总数', value: o?.studentCount, icon: 'User', color: '#2f54eb' },
    { label: '教师总数', value: o?.teacherCount, icon: 'Avatar', color: '#13c2c2' },
    { label: '课程总数', value: o?.courseCount, icon: 'Notebook', color: '#722ed1' },
    { label: '教学班总数', value: o?.teachingClassCount, icon: 'Reading', color: '#fa8c16' },
    { label: '本学期选课数', value: o?.currentSemesterSelectedCount, icon: 'ShoppingCart', color: '#52c41a' },
    { label: '待审核成绩', value: o?.submittedGradeCount, icon: 'Finished', color: '#eb2f96' },
    { label: '待处理异议', value: o?.pendingAppealCount, icon: 'ChatDotSquare', color: '#f5222d' },
  ]
})

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    // 核心概览与各参考统计独立加载：单个端点失败不清空整页（Promise.allSettled）
    const [ovRes, depRes, trendRes, classRes] = await Promise.allSettled([
      overviewApi(),
      byDepartment(),
      trendApi(),
      classList({ page: 1, size: 100 }),
    ])
    if (seq !== reqSeq) return
    if (ovRes.status === 'fulfilled') overviewData.value = ovRes.value
    if (depRes.status === 'fulfilled') departments.value = depRes.value
    if (trendRes.status === 'fulfilled') trend.value = trendRes.value
    // 全校分数分布：逐班级聚合 by-class 分布桶（仅已发布成绩，按有效总分）
    if (classRes.status === 'fulfilled') {
      const results = await Promise.allSettled(classRes.value.records.map((c) => byClass(c.id)))
      if (seq !== reqSeq) return
      const sums = new Map<string, number>()
      for (const r of results) {
        if (r.status !== 'fulfilled') continue
        for (const b of r.value.distribution) {
          sums.set(b.label, (sums.get(b.label) ?? 0) + b.count)
        }
      }
      distribution.value = BUCKET_LABELS.map((label) => ({ label, count: sums.get(label) ?? 0 }))
    }
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

const deptBarItems = computed(() =>
  departments.value
    .filter((d) => d.avgScore != null)
    .map((d) => ({ name: d.departmentName, value: d.avgScore as number })),
)

const totalGraded = computed(() => distribution.value.reduce((s, b) => s + b.count, 0))
const passCount = computed(() =>
  distribution.value.filter((b) => b.label !== '<60').reduce((s, b) => s + b.count, 0),
)
const pieItems = computed(() => [
  { name: '及格', value: passCount.value },
  { name: '不及格', value: totalGraded.value - passCount.value },
])
const hasDistribution = computed(() => totalGraded.value > 0)

function go(path: string) {
  void router.push(path)
}
</script>

<template>
  <div class="dashboard-page" v-loading="loading">
    <el-row :gutter="12" class="stat-cards">
      <el-col v-for="card in cards" :key="card.label" :xs="12" :sm="8" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-icon" :style="{ color: card.color }">
            <el-icon :size="26"><component :is="card.icon" /></el-icon>
          </div>
          <div class="stat-value">{{ card.value ?? '—' }}</div>
          <div class="stat-label">{{ card.label }}</div>
        </el-card>
      </el-col>
    </el-row>

    <div class="toolbar">
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <el-button type="primary" plain @click="go('/admin/school-stats')">学院统计</el-button>
      <el-button plain @click="go('/admin/grade-review')">成绩审核</el-button>
      <el-button plain @click="go('/admin/appeals')">异议处理</el-button>
      <span class="toolbar-tip">统计口径：仅已发布成绩；补考通过按 60 计；重修取最高一次</span>
    </div>

    <el-row :gutter="12" class="chart-row">
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="chart-card">
          <div class="chart-scroll">
            <BarRank v-if="deptBarItems.length" :items="deptBarItems" title="各学院平均分" value-name="平均分" />
            <el-empty v-else description="暂无已发布成绩，无法统计学院平均分" :image-size="80" />
          </div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="chart-card">
          <div class="chart-scroll">
            <PieRate v-if="hasDistribution" :data="pieItems" title="全校及格率" :colors="['#52c41a', '#f5222d']" />
            <el-empty v-else description="暂无已发布成绩，无法统计及格率" :image-size="80" />
          </div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="chart-card">
          <div class="chart-scroll">
            <LineTrend v-if="trend.length" :data="trend" title="学期平均 GPA 趋势" />
            <el-empty v-else description="暂无跨学期已发布成绩" :image-size="80" />
          </div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="chart-card">
          <div class="chart-scroll">
            <Histogram v-if="hasDistribution" :data="distribution" title="全校分数分布" />
            <el-empty v-else description="暂无已发布成绩，无法统计分数分布" :image-size="80" />
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.stat-cards {
  margin-bottom: 12px;
  row-gap: 12px;
}

.stat-card {
  text-align: center;
}

.stat-icon {
  margin-bottom: 4px;
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.stat-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.toolbar-tip {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.chart-row {
  row-gap: 12px;
}

.chart-card :deep(.el-card__body) {
  padding: 12px;
}

/* 375px 窄屏：图表容器横滑，不撑破布局 */
.chart-scroll {
  overflow-x: auto;
}
</style>