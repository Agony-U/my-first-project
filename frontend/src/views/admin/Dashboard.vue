<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Calendar,
  ChatDotSquare,
  Finished,
  InfoFilled,
  PieChart,
  Refresh,
} from '@element-plus/icons-vue'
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
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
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

// ---- 欢迎横幅：问候语 + 当前日期 ----
const now = new Date()
const hour = now.getHours()
const greeting =
  hour < 6 ? '夜深了' : hour < 12 ? '上午好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好'
const displayName = computed(() => auth.user?.realName ?? auth.user?.username ?? '管理员')
const welcomeText = computed(() => greeting + '，' + displayName.value)
const WEEKDAYS = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
const todayText =
  now.getFullYear() +
  ' 年 ' +
  (now.getMonth() + 1) +
  ' 月 ' +
  now.getDate() +
  ' 日 · ' +
  WEEKDAYS[now.getDay()]

// 首次加载显示骨架屏；刷新时保留已有数据，仅按钮进入 loading
const showSkeleton = computed(() => loading.value && !overviewData.value)
</script>

<template>
  <div class="dashboard-page" :aria-busy="loading">
    <!-- 欢迎横幅 -->
    <section class="hero">
      <div class="hero-main">
        <span class="hero-eyebrow">
          <span class="hero-dot" aria-hidden="true"></span>
          管理员工作台 · 数据仪表盘
        </span>
        <h1 class="hero-title">{{ welcomeText }}</h1>
        <p class="hero-sub">
          <span class="hero-date">
            <el-icon :size="14"><Calendar /></el-icon>
            {{ todayText }}
          </span>
          <span class="hero-sep" aria-hidden="true"></span>
          <span>以下为全校教学运行数据概览</span>
        </p>
      </div>
      <div class="hero-actions">
        <el-button :icon="Refresh" :loading="loading" class="hero-btn hero-btn-ghost" @click="load">
          刷新
        </el-button>
        <el-button :icon="PieChart" class="hero-btn hero-btn-solid" @click="go('/admin/school-stats')">
          学院统计
        </el-button>
        <el-button :icon="Finished" class="hero-btn hero-btn-ghost" @click="go('/admin/grade-review')">
          成绩审核
        </el-button>
        <el-button
          :icon="ChatDotSquare"
          class="hero-btn hero-btn-ghost"
          @click="go('/admin/appeals')"
        >
          异议处理
        </el-button>
      </div>
    </section>

    <div class="section-head">
      <div>
        <h2 class="section-title">数据概览</h2>
        <p class="section-desc">实时汇总全校教学运行的关键数据</p>
      </div>
      <p class="section-tip">
        <el-icon :size="14"><InfoFilled /></el-icon>
        <span>统计口径：仅已发布成绩；补考通过按 60 计；重修取最高一次</span>
      </p>
    </div>

    <!-- 首次加载骨架屏 -->
    <template v-if="showSkeleton">
      <div class="stat-grid" aria-hidden="true">
        <div v-for="n in 7" :key="'stat-sk-' + n" class="stat-skeleton-card">
          <el-skeleton animated :rows="2" />
        </div>
      </div>
      <div class="chart-grid" aria-hidden="true">
        <el-card v-for="n in 4" :key="'chart-sk-' + n" shadow="never" class="chart-card chart-skeleton">
          <el-skeleton animated :rows="6" />
        </el-card>
      </div>
    </template>

    <template v-else>
      <!-- KPI 指标卡 -->
      <div class="stat-grid">
        <el-card v-for="card in cards" :key="card.label" shadow="never" class="stat-card">
          <div
            class="stat-icon"
            :style="{ color: card.color, background: card.color + '14' }"
            aria-hidden="true"
          >
            <el-icon :size="24"><component :is="card.icon" /></el-icon>
          </div>
          <div class="stat-info">
            <div class="stat-label">{{ card.label }}</div>
            <div class="stat-value">{{ card.value ?? '—' }}</div>
          </div>
        </el-card>
      </div>

      <!-- 图表区：统一标题栏 -->
      <div class="chart-grid">
        <el-card shadow="never" class="chart-card">
          <template #header>
            <div class="chart-head">
              <div class="chart-heading">
                <span class="chart-dot chart-dot--blue" aria-hidden="true"></span>
                <h3 class="chart-title">各学院平均分</h3>
              </div>
              <span class="chart-sub">按学院对比已发布成绩的平均分</span>
            </div>
          </template>
          <div class="chart-scroll">
            <BarRank
              v-if="deptBarItems.length"
              :items="deptBarItems"
              title="各学院平均分"
              value-name="平均分"
              hide-title
            />
            <el-empty v-else description="暂无已发布成绩，无法统计学院平均分" :image-size="80" />
          </div>
        </el-card>

        <el-card shadow="never" class="chart-card">
          <template #header>
            <div class="chart-head">
              <div class="chart-heading">
                <span class="chart-dot chart-dot--green" aria-hidden="true"></span>
                <h3 class="chart-title">全校及格率</h3>
              </div>
              <span class="chart-sub">及格 / 不及格人数占比</span>
            </div>
          </template>
          <div class="chart-scroll">
            <PieRate
              v-if="hasDistribution"
              :data="pieItems"
              title="全校及格率"
              :colors="['#52c41a', '#f5222d']"
              hide-title
            />
            <el-empty v-else description="暂无已发布成绩，无法统计及格率" :image-size="80" />
          </div>
        </el-card>

        <el-card shadow="never" class="chart-card">
          <template #header>
            <div class="chart-head">
              <div class="chart-heading">
                <span class="chart-dot chart-dot--purple" aria-hidden="true"></span>
                <h3 class="chart-title">学期平均 GPA 趋势</h3>
              </div>
              <span class="chart-sub">跨学期平均绩点变化</span>
            </div>
          </template>
          <div class="chart-scroll">
            <LineTrend
              v-if="trend.length"
              :data="trend"
              title="学期平均 GPA 趋势"
              hide-title
            />
            <el-empty v-else description="暂无跨学期已发布成绩" :image-size="80" />
          </div>
        </el-card>

        <el-card shadow="never" class="chart-card">
          <template #header>
            <div class="chart-head">
              <div class="chart-heading">
                <span class="chart-dot chart-dot--cyan" aria-hidden="true"></span>
                <h3 class="chart-title">全校分数分布</h3>
              </div>
              <span class="chart-sub">按分数段统计已发布成绩人数</span>
            </div>
          </template>
          <div class="chart-scroll">
            <Histogram
              v-if="hasDistribution"
              :data="distribution"
              title="全校分数分布"
              hide-title
            />
            <el-empty v-else description="暂无已发布成绩，无法统计分数分布" :image-size="80" />
          </div>
        </el-card>
      </div>
    </template>
  </div>
</template>

<style scoped>
.dashboard-page {
  display: flex;
  flex-direction: column;
}

/* ---------- 欢迎横幅 ---------- */
.hero {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 20px 24px;
  overflow: hidden;
  margin-bottom: 20px;
  padding: 26px 28px;
  border-radius: 18px;
  color: #fff;
  background: var(--brand-gradient-deep);
  box-shadow: 0 24px 46px -30px rgba(18, 38, 120, 0.7);
}

.hero::before {
  content: '';
  position: absolute;
  top: -150px;
  right: -90px;
  width: 360px;
  height: 360px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(107, 140, 255, 0.5) 0%, rgba(107, 140, 255, 0) 68%);
  pointer-events: none;
}

.hero::after {
  content: '';
  position: absolute;
  left: 32%;
  bottom: -180px;
  width: 300px;
  height: 300px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(76, 110, 245, 0.32) 0%, rgba(76, 110, 245, 0) 70%);
  pointer-events: none;
}

.hero-main {
  position: relative;
  z-index: 1;
  min-width: 0;
}

.hero-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  letter-spacing: 0.08em;
  color: #c7d4ff;
}

.hero-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #86a2ff;
  box-shadow: 0 0 0 4px rgba(134, 162, 255, 0.18);
}

.hero-title {
  margin: 10px 0 0;
  font-size: 26px;
  font-weight: 700;
  line-height: 1.35;
  letter-spacing: 0.01em;
}

.hero-sub {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin: 10px 0 0;
  font-size: 13px;
  color: rgba(224, 231, 255, 0.78);
}

.hero-date {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #e6ecff;
  font-weight: 500;
}

.hero-sep {
  width: 1px;
  height: 12px;
  background: rgba(255, 255, 255, 0.25);
}

.hero-actions {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.hero-actions :deep(.el-button) {
  height: 36px;
  margin-left: 0;
  padding: 0 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
}

.hero-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.hero-btn-ghost {
  color: #fff;
  background: rgba(255, 255, 255, 0.1);
  border-color: rgba(255, 255, 255, 0.2);
}

.hero-btn-ghost:hover,
.hero-btn-ghost:focus-visible {
  color: #fff;
  background: rgba(255, 255, 255, 0.18);
  border-color: rgba(255, 255, 255, 0.34);
}

.hero-btn-solid {
  color: var(--brand-600);
  font-weight: 600;
  background: #fff;
  border-color: #fff;
  box-shadow: 0 8px 18px -10px rgba(0, 0, 0, 0.35);
}

.hero-btn-solid:hover,
.hero-btn-solid:focus-visible {
  color: var(--brand-700);
  background: #f0f4ff;
  border-color: #f0f4ff;
}

/* ---------- 区块标题 / 统计口径 ---------- */
.section-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin: 0 2px 12px;
}

.section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-1);
}

.section-desc {
  margin: 4px 0 0;
  font-size: 12.5px;
  color: var(--text-3);
}

.section-tip {
  display: inline-flex;
  align-items: flex-start;
  gap: 6px;
  margin: 0;
  max-width: 100%;
  padding: 5px 10px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  background: var(--surface-soft);
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-2);
}

.section-tip .el-icon {
  flex-shrink: 0;
  margin-top: 3px;
  color: var(--brand-500);
}

/* ---------- KPI 指标卡 ---------- */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.stat-card {
  border-radius: var(--radius-card);
}

.stat-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px;
}

.stat-card:hover {
  transform: translateY(-2px);
  border-color: #dbe4fb;
  box-shadow: var(--shadow-hover);
}

.stat-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 48px;
  width: 48px;
  height: 48px;
  border-radius: 14px;
}

.stat-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.stat-label {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.4;
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.02em;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}

.stat-skeleton-card {
  min-height: 86px;
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  box-shadow: var(--shadow-card);
}

/* ---------- 图表卡片 ---------- */
.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.chart-card :deep(.el-card__header) {
  padding: 14px 18px;
  border-bottom: 1px solid var(--line-soft);
}

.chart-card :deep(.el-card__body) {
  padding: 8px 12px 14px;
}

.chart-skeleton :deep(.el-card__body) {
  min-height: 320px;
  padding: 18px;
}

.chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 4px 12px;
}

.chart-heading {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.chart-dot {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.chart-dot--blue {
  background: #2f54eb;
  box-shadow: 0 0 0 3px rgba(47, 84, 235, 0.12);
}

.chart-dot--green {
  background: #52c41a;
  box-shadow: 0 0 0 3px rgba(82, 196, 26, 0.12);
}

.chart-dot--purple {
  background: #722ed1;
  box-shadow: 0 0 0 3px rgba(114, 46, 209, 0.12);
}

.chart-dot--cyan {
  background: #13c2c2;
  box-shadow: 0 0 0 3px rgba(19, 194, 194, 0.12);
}

.chart-title {
  margin: 0;
  font-size: 14.5px;
  font-weight: 600;
  color: var(--text-1);
  white-space: nowrap;
}

.chart-sub {
  font-size: 12px;
  color: var(--text-3);
}

/* 375px 窄屏：图表容器横滑，不撑破布局 */
.chart-scroll {
  overflow-x: auto;
}

@media (max-width: 1199px) {
  .stat-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 991px) {
  .chart-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .stat-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .hero {
    padding: 22px 20px;
  }

  .hero-title {
    font-size: 22px;
  }
}

@media (max-width: 700px) {
  .hero-actions {
    width: 100%;
  }
}

@media (max-width: 575px) {
  .hero {
    margin-bottom: 16px;
    padding: 20px 16px;
    border-radius: 16px;
  }

  .hero-title {
    font-size: 20px;
  }

  .hero-actions :deep(.el-button) {
    flex: 1 1 calc(50% - 4px);
    padding: 0 8px;
  }

  .stat-grid {
    gap: 10px;
    margin-bottom: 16px;
  }

  .stat-card :deep(.el-card__body) {
    gap: 10px;
    padding: 14px 12px;
  }

  .stat-icon {
    flex-basis: 40px;
    width: 40px;
    height: 40px;
    border-radius: 12px;
  }

  .stat-icon .el-icon {
    font-size: 20px;
  }

  .stat-label {
    font-size: 12px;
    line-height: 1.35;
  }

  .stat-value {
    font-size: 24px;
  }

  .stat-skeleton-card {
    padding: 14px 12px;
  }

  .chart-grid {
    gap: 12px;
  }

  .chart-card :deep(.el-card__header) {
    padding: 12px 14px;
  }

  .chart-card :deep(.el-card__body) {
    padding: 6px 6px 10px;
  }

  .chart-sub {
    display: none;
  }
}
</style>
