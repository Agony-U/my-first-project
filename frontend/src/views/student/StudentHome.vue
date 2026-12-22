<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight,
  Calendar,
  ChatDotSquare,
  DataAnalysis,
  Medal,
  Notebook,
  Printer,
  Refresh,
  ShoppingCart,
  TrendCharts,
  Trophy,
} from '@element-plus/icons-vue'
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
  return rank == null ? '暂无排名' : '第 ' + rank + ' 名'
}

const trend = computed(() => me.value?.semesterTrend ?? [])

const entries = [
  {
    label: '我的成绩',
    desc: '查看各学期已发布成绩与绩点',
    icon: DataAnalysis,
    color: '#2f54eb',
    path: '/student/my-grades',
  },
  {
    label: '成绩单打印',
    desc: '预览并打印或导出 Excel 成绩单',
    icon: Printer,
    color: '#0d9488',
    path: '/student/transcript',
  },
  {
    label: '选课中心',
    desc: '浏览开课计划，选择本学期课程',
    icon: ShoppingCart,
    color: '#d97706',
    path: '/student/selection',
  },
  {
    label: '我的异议',
    desc: '对成绩有疑问时提交并跟踪异议',
    icon: ChatDotSquare,
    color: '#eb2f96',
    path: '/student/appeals',
  },
]

function go(path: string) {
  void router.push(path)
}

// ---- 欢迎区：问候语 + 当前日期 ----
const now = new Date()
const hour = now.getHours()
const greeting =
  hour < 6 ? '夜深了' : hour < 12 ? '上午好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好'
const WEEKDAYS = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
const todayText =
  now.getFullYear() +
  ' 年 ' +
  (now.getMonth() + 1) +
  ' 月 ' +
  now.getDate() +
  ' 日 · ' +
  WEEKDAYS[now.getDay()]
const displayName = computed(() => auth.user?.realName ?? auth.user?.username ?? '同学')
const welcomeText = computed(() => displayName.value + '，' + greeting)

// ---- 学业指标卡 ----
interface StatItem {
  label: string
  value: string
  icon: unknown
  color: string
  isText?: boolean
}

const statItems = computed<StatItem[]>(() => [
  {
    label: '平均绩点（GPA）',
    value: formatScore(me.value?.gpa),
    icon: TrendCharts,
    color: '#2f54eb',
  },
  {
    label: '已获学分',
    value: formatScore(me.value?.earnedCredits),
    icon: Notebook,
    color: '#13c2c2',
  },
  {
    label: '班级排名',
    value: rankText(me.value?.classRank),
    icon: Medal,
    color: '#fa8c16',
    isText: true,
  },
  {
    label: '专业排名',
    value: rankText(me.value?.majorRank),
    icon: Trophy,
    color: '#722ed1',
    isText: true,
  },
])
</script>

<template>
  <div class="home" v-loading="loading">
    <!-- 欢迎区 -->
    <section class="hero">
      <div class="hero-main">
        <span class="hero-eyebrow">
          <span class="hero-dot" aria-hidden="true"></span>
          学生首页 · 学业概览
        </span>
        <h1 class="hero-title">{{ welcomeText }}</h1>
        <p class="hero-sub">
          <span class="hero-date">
            <el-icon :size="14"><Calendar /></el-icon>
            {{ todayText }}
          </span>
          <span class="hero-sep" aria-hidden="true"></span>
          <span>欢迎使用大学成绩管理系统，这里是你本学期的学业概览。</span>
        </p>
        <p class="hero-guide">
          在「我的成绩」查看已发布成绩，在「成绩单」打印或下载 Excel 成绩单，对成绩有疑问可提交异议。
        </p>
      </div>
      <div class="hero-actions">
        <el-button :icon="Refresh" :loading="loading" class="hero-btn" @click="load">刷新</el-button>
      </div>
    </section>

    <div class="section-head">
      <div>
        <h2 class="section-title">学业概览</h2>
        <p class="section-desc">根据已发布成绩实时汇总</p>
      </div>
    </div>

    <!-- 学业指标卡 -->
    <div class="stat-grid">
      <el-card v-for="item in statItems" :key="item.label" shadow="never" class="stat-card">
        <div
          class="stat-icon"
          :style="{ color: item.color, background: item.color + '14' }"
          aria-hidden="true"
        >
          <el-icon :size="24"><component :is="item.icon" /></el-icon>
        </div>
        <div class="stat-info">
          <div class="stat-label">{{ item.label }}</div>
          <div class="stat-value" :class="{ 'stat-value--text': item.isText }">{{ item.value }}</div>
        </div>
      </el-card>
    </div>

    <div class="section-head">
      <div>
        <h2 class="section-title">快捷入口</h2>
        <p class="section-desc">常用功能，一步直达</p>
      </div>
    </div>

    <!-- 快捷入口卡片 -->
    <div class="entry-grid">
      <button
        v-for="e in entries"
        :key="e.path"
        type="button"
        class="entry-card"
        :aria-label="e.label"
        @click="go(e.path)"
      >
        <span class="entry-top">
          <span
            class="entry-icon"
            :style="{ color: e.color, background: e.color + '14' }"
            aria-hidden="true"
          >
            <el-icon :size="20"><component :is="e.icon" /></el-icon>
          </span>
          <el-icon class="entry-arrow" :size="16" aria-hidden="true"><ArrowRight /></el-icon>
        </span>
        <span class="entry-title">{{ e.label }}</span>
        <span class="entry-desc">{{ e.desc }}</span>
      </button>
    </div>

    <!-- GPA 趋势 -->
    <el-card shadow="never" class="chart-card">
      <template #header>
        <div class="chart-head">
          <div class="chart-heading">
            <span class="chart-dot" aria-hidden="true"></span>
            <h3 class="chart-title">我的学期 GPA 趋势</h3>
          </div>
          <span class="chart-sub">各学期平均绩点变化</span>
        </div>
      </template>
      <div class="chart-scroll">
        <LineTrend
          v-if="trend.length"
          :data="trend"
          title="我的学期 GPA 趋势"
          value-name="GPA"
          hide-title
        />
        <el-empty v-else description="暂无跨学期已发布成绩" :image-size="80" />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.home {
  display: flex;
  flex-direction: column;
}

/* ---------- 欢迎区 ---------- */
.hero {
  position: relative;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px 24px;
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
  top: -160px;
  right: -100px;
  width: 380px;
  height: 380px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(107, 140, 255, 0.5) 0%, rgba(107, 140, 255, 0) 68%);
  pointer-events: none;
}

.hero::after {
  content: '';
  position: absolute;
  left: 34%;
  bottom: -190px;
  width: 300px;
  height: 300px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(76, 110, 245, 0.3) 0%, rgba(76, 110, 245, 0) 70%);
  pointer-events: none;
}

.hero-main {
  position: relative;
  z-index: 1;
  min-width: 0;
  flex: 1;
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
  color: rgba(224, 231, 255, 0.8);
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

.hero-guide {
  max-width: 760px;
  margin: 10px 0 0;
  font-size: 12.5px;
  line-height: 1.7;
  color: rgba(214, 224, 255, 0.72);
}

.hero-actions {
  position: relative;
  z-index: 1;
}

.hero-actions :deep(.el-button) {
  height: 36px;
  margin-left: 0;
  padding: 0 16px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
  color: #fff;
  background: rgba(255, 255, 255, 0.1);
  border-color: rgba(255, 255, 255, 0.22);
}

.hero-actions :deep(.el-button:hover),
.hero-actions :deep(.el-button:focus-visible) {
  color: #fff;
  background: rgba(255, 255, 255, 0.18);
  border-color: rgba(255, 255, 255, 0.36);
}

/* ---------- 区块标题 ---------- */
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

/* ---------- 学业指标卡 ---------- */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 22px;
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
  line-height: 1.4;
  color: var(--text-2);
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.02em;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}

.stat-value--text {
  font-size: 22px;
  letter-spacing: 0;
}

/* ---------- 快捷入口 ---------- */
.entry-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.entry-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
  padding: 16px 16px 15px;
  text-align: left;
  font: inherit;
  color: inherit;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

.entry-card:hover {
  transform: translateY(-2px);
  border-color: #dbe4fb;
  box-shadow: var(--shadow-hover);
}

.entry-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  margin-bottom: 6px;
}

.entry-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 12px;
}

.entry-arrow {
  color: #b6c1d4;
  transition: color 0.18s ease, transform 0.18s ease;
}

.entry-card:hover .entry-arrow {
  color: var(--brand-500);
  transform: translateX(2px);
}

.entry-title {
  font-size: 14.5px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-1);
}

.entry-desc {
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--text-2);
}

/* ---------- GPA 趋势卡片 ---------- */
.chart-card :deep(.el-card__header) {
  padding: 14px 18px;
  border-bottom: 1px solid var(--line-soft);
}

.chart-card :deep(.el-card__body) {
  padding: 8px 12px 14px;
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
  background: #722ed1;
  box-shadow: 0 0 0 3px rgba(114, 46, 209, 0.12);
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

.chart-scroll {
  overflow-x: auto;
}

@media (max-width: 1100px) {
  .stat-grid,
  .entry-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .hero {
    align-items: flex-start;
    padding: 22px 20px;
  }

  .hero-title {
    font-size: 22px;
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

  .stat-grid,
  .entry-grid {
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

  .stat-value--text {
    font-size: 19px;
  }

  .entry-card {
    padding: 14px 13px 13px;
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
