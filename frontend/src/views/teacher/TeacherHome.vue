<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Calendar, ChatDotSquare, Reading, TrendCharts } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

const entries = [
  {
    title: '我的教学班',
    desc: '查看任课班级，录入与提交成绩',
    icon: Reading,
    color: '#2f54eb',
    path: '/teacher/my-classes',
  },
  {
    title: '班级统计',
    desc: '分数分布、及格率与成绩排名，导出成绩表',
    icon: TrendCharts,
    color: '#0d9488',
    path: '/teacher/class-stats',
  },
  {
    title: '成绩异议',
    desc: '处理学生申诉，必要时转教务决定',
    icon: ChatDotSquare,
    color: '#d97706',
    path: '/teacher/appeals',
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
const displayName = computed(() => auth.user?.realName ?? auth.user?.username ?? '老师')
const welcomeText = computed(() => displayName.value + '，' + greeting)
</script>

<template>
  <div class="home">
    <!-- 欢迎区 -->
    <section class="hero">
      <div class="hero-main">
        <span class="hero-eyebrow">
          <span class="hero-dot" aria-hidden="true"></span>
          教师首页 · 教学管理
        </span>
        <h1 class="hero-title">{{ welcomeText }}</h1>
        <p class="hero-sub">
          <span class="hero-date">
            <el-icon :size="14"><Calendar /></el-icon>
            {{ todayText }}
          </span>
          <span class="hero-sep" aria-hidden="true"></span>
          <span>{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</span>
        </p>
        <p class="hero-guide">
          请从下方入口或左侧菜单进入：在「我的教学班」录入与提交成绩，在「班级统计」查看分布与排名，在「成绩异议」处理学生申诉。
        </p>
      </div>
      <div class="hero-actions">
        <span class="hero-badge">教师工作台</span>
      </div>
    </section>

    <div class="section-head">
      <div>
        <h2 class="section-title">教学管理</h2>
        <p class="section-desc">常用功能，一步直达</p>
      </div>
    </div>

    <!-- 快捷入口卡片 -->
    <div class="entry-grid">
      <button
        v-for="(e, i) in entries"
        :key="e.path"
        type="button"
        class="entry-card"
        :aria-label="e.title"
        @click="go(e.path)"
      >
        <span class="entry-top">
          <span
            class="entry-icon"
            :style="{ color: e.color, background: e.color + '14' }"
            aria-hidden="true"
          >
            <el-icon :size="22"><component :is="e.icon" /></el-icon>
          </span>
          <span class="entry-index" aria-hidden="true">{{ '0' + (i + 1) }}</span>
        </span>
        <span class="entry-title">{{ e.title }}</span>
        <span class="entry-desc">{{ e.desc }}</span>
        <span class="entry-action" :style="{ color: e.color }">
          进入
          <el-icon :size="14" aria-hidden="true"><ArrowRight /></el-icon>
        </span>
      </button>
    </div>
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
  margin-bottom: 22px;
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

.hero-badge {
  display: inline-flex;
  align-items: center;
  height: 30px;
  padding: 0 14px;
  border-radius: 999px;
  font-size: 12px;
  letter-spacing: 0.04em;
  color: #e6ecff;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.18);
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

/* ---------- 快捷入口卡片 ---------- */
.entry-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.entry-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 5px;
  min-width: 0;
  padding: 22px 22px 20px;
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
  margin-bottom: 10px;
}

.entry-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  border-radius: 14px;
}

.entry-index {
  font-size: 26px;
  font-weight: 700;
  line-height: 1;
  letter-spacing: -0.02em;
  color: #e3e9f5;
  font-variant-numeric: tabular-nums;
  user-select: none;
}

.entry-title {
  font-size: 16px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-1);
}

.entry-desc {
  font-size: 13px;
  line-height: 1.65;
  color: var(--text-2);
}

.entry-action {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  margin-top: 10px;
  font-size: 13px;
  font-weight: 500;
  transition: gap 0.18s ease;
}

.entry-card:hover .entry-action {
  gap: 6px;
}

@media (max-width: 768px) {
  .hero {
    align-items: flex-start;
    margin-bottom: 18px;
    padding: 22px 20px;
  }

  .hero-title {
    font-size: 22px;
  }
}

@media (max-width: 720px) {
  .entry-grid {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .entry-card {
    padding: 18px 18px 16px;
  }
}

@media (max-width: 575px) {
  .hero {
    padding: 20px 16px;
    border-radius: 16px;
  }

  .hero-title {
    font-size: 20px;
  }

  .hero-badge {
    display: none;
  }
}
</style>
