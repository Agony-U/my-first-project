<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Download, Printer, Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { my as myGradesApi } from '@/api/grade'
import type { MyGradesView } from '@/types/grade'
import type { GradeView } from '@/types/grade'
import { studentMe } from '@/api/stats'
import type { StudentMeStats } from '@/api/stats'
import { my as myEnrollmentsApi } from '@/api/enrollment'
import type { EnrollmentView } from '@/api/enrollment'
import { exportTranscript } from '@/api/export'
import { useAuthStore } from '@/stores/auth'
import { formatScore } from '@/utils/format'

const auth = useAuthStore()
const loading = ref(false)
const exporting = ref(false)
const myView = ref<MyGradesView | null>(null)
const me = ref<StudentMeStats | null>(null)
const enrollments = ref<EnrollmentView[]>([])
let reqSeq = 0

const grades = computed<GradeView[]>(() => myView.value?.grades ?? [])

const enrollmentById = computed(() => {
  const map = new Map<number, EnrollmentView>()
  for (const e of enrollments.value) {
    map.set(e.id, e)
  }
  return map
})

interface SemesterGroup {
  key: number
  name: string
  rows: GradeView[]
}

// GradeView 无学期字段：以 enrollmentId 关联选课记录取学期；参考加载失败时回退单组
const groups = computed<SemesterGroup[]>(() => {
  const map = new Map<number, SemesterGroup>()
  for (const g of grades.value) {
    const enr = enrollmentById.value.get(g.enrollmentId)
    const key = enr?.semesterId ?? 0
    const name = enr?.semesterName ?? '全部学期'
    let group = map.get(key)
    if (!group) {
      group = { key, name, rows: [] }
      map.set(key, group)
    }
    group.rows.push(g)
  }
  return [...map.values()].sort((a, b) => a.key - b.key)
})

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    // 成绩为核心；统计与选课参考独立加载，失败不影响成绩单主体
    const [gradesRes, meRes, enrRes] = await Promise.allSettled([
      myGradesApi(),
      studentMe(),
      myEnrollmentsApi(),
    ])
    if (seq !== reqSeq) return
    if (gradesRes.status === 'fulfilled') myView.value = gradesRes.value
    if (meRes.status === 'fulfilled') me.value = meRes.value
    if (enrRes.status === 'fulfilled') enrollments.value = enrRes.value
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

const studentName = computed(() => auth.user?.realName ?? '—')
const studentNo = computed(() => grades.value[0]?.studentNo ?? auth.user?.username ?? '—')
const printDate = computed(() => new Date().toLocaleDateString('zh-CN'))

const gpaText = computed(() => formatScore(me.value?.gpa ?? myView.value?.gpa))

// 统计端点失败时前端兜底：同课程取有效总分最高一条，>=60 累加学分
const earnedCreditsText = computed(() => {
  if (me.value) return formatScore(me.value.earnedCredits)
  const best = new Map<number, GradeView>()
  for (const g of grades.value) {
    if (g.courseId == null) continue
    const prev = best.get(g.courseId)
    if (!prev || (g.effectiveTotal ?? -1) > (prev.effectiveTotal ?? -1)) {
      best.set(g.courseId, g)
    }
  }
  let sum = 0
  for (const g of best.values()) {
    if ((g.effectiveTotal ?? 0) >= 60) sum += g.credit ?? 0
  }
  return String(Math.round(sum * 10) / 10)
})

function rankText(rank: number | null | undefined): string {
  return rank == null ? '暂无排名' : '第 ' + rank + ' 名'
}
const classRankText = computed(() => rankText(me.value?.classRank ?? myView.value?.classRank))
const majorRankText = computed(() => rankText(me.value?.majorRank ?? myView.value?.majorRank))

function makeupText(g: GradeView): string {
  if (g.makeupScore == null) return '—'
  return g.isMakeupPassed === 1 ? '补考60' : '补考' + formatScore(g.makeupScore) + '未过'
}

function retakeText(g: GradeView): string {
  return g.isRetake === 1 ? '重修' : '—'
}

function doPrint() {
  window.print()
}

async function doExport() {
  exporting.value = true
  try {
    await exportTranscript()
    ElMessage.success('成绩单 Excel 已开始下载')
  } catch {
    // 错误提示由 http 拦截器统一处理（含 blob JSON 容错）
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <div class="transcript-page">
    <div class="toolbar no-print">
      <el-button type="primary" :icon="Printer" @click="doPrint">打印成绩单</el-button>
      <el-button :icon="Download" :loading="exporting" @click="doExport">下载 Excel</el-button>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">仅含已发布成绩；打印时自动隐藏导航与按钮（A4 版式）</span>
    </div>

    <div class="transcript-sheet" v-loading="loading">
      <header class="sheet-header">
        <h1>江西理工大学工业软件学院</h1>
        <h2>学生成绩单</h2>
      </header>

      <div class="student-info">
        <span>姓名：{{ studentName }}</span>
        <span>学号：{{ studentNo }}</span>
        <span>打印日期：{{ printDate }}</span>
      </div>

      <template v-if="grades.length">
        <section v-for="group in groups" :key="group.key" class="semester-block">
          <h3>{{ group.name }}</h3>
          <table class="grade-table">
            <thead>
              <tr>
                <th>课程</th>
                <th>学分</th>
                <th>平时</th>
                <th>实验</th>
                <th>期末</th>
                <th>总分</th>
                <th>绩点</th>
                <th>补考</th>
                <th>重修</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="g in group.rows" :key="g.id">
                <td class="course-cell">{{ g.courseName ?? '—' }}（{{ g.courseCode ?? '—' }}）</td>
                <td>{{ formatScore(g.credit) }}</td>
                <td>{{ formatScore(g.usualScore) }}</td>
                <td>{{ formatScore(g.experimentScore) }}</td>
                <td>{{ formatScore(g.finalScore) }}</td>
                <td>{{ formatScore(g.effectiveTotal) }}</td>
                <td>{{ formatScore(g.effectivePoint) }}</td>
                <td>{{ makeupText(g) }}</td>
                <td>{{ retakeText(g) }}</td>
              </tr>
            </tbody>
          </table>
        </section>
      </template>
      <el-empty v-else-if="!loading" description="暂无已发布成绩" :image-size="80" />

      <footer class="summary">
        <span>平均绩点（GPA）：{{ gpaText }}</span>
        <span>已获学分：{{ earnedCreditsText }}</span>
        <span>班级排名：{{ classRankText }}</span>
        <span>专业排名：{{ majorRankText }}</span>
      </footer>

      <p class="note">
        说明：本成绩单仅含已发布成绩；补考通过后总分按 60 计（标注「补考60」）；重修课程 GPA 取最高一次；总分/绩点为有效值。
      </p>
    </div>
  </div>
</template>

<style scoped>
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

.transcript-sheet {
  max-width: 900px;
  margin: 0 auto;
  padding: 32px 40px;
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.sheet-header {
  text-align: center;
  margin-bottom: 16px;
}

.sheet-header h1 {
  font-size: 20px;
  letter-spacing: 2px;
  margin: 0 0 6px;
  color: var(--el-text-color-primary);
}

.sheet-header h2 {
  font-size: 17px;
  font-weight: 600;
  margin: 0;
  color: var(--el-text-color-primary);
}

.student-info {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  font-size: 14px;
  margin-bottom: 14px;
}

.semester-block {
  margin-bottom: 14px;
}

.semester-block h3 {
  font-size: 14px;
  margin: 0 0 6px;
  color: var(--el-text-color-primary);
}

.grade-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.grade-table th,
.grade-table td {
  border: 1px solid #909399;
  padding: 6px 8px;
  text-align: center;
}

.grade-table th {
  background: #f5f7fa;
  font-weight: 600;
  print-color-adjust: exact;
  -webkit-print-color-adjust: exact;
}

.course-cell {
  text-align: left;
  min-width: 160px;
}

.summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  font-size: 14px;
  font-weight: 600;
  margin-top: 16px;
}

.note {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 12px;
}

/* 375px 窄屏：成绩单表格横滑，卡片不撑破布局 */
@media (max-width: 768px) {
  .transcript-sheet {
    padding: 16px 12px;
    overflow-x: auto;
  }

  .grade-table {
    min-width: 640px;
  }
}

@media print {
  .toolbar {
    display: none;
  }

  .transcript-sheet {
    max-width: none;
    width: 100%;
    margin: 0;
    padding: 0;
    border: none;
    border-radius: 0;
    overflow: visible;
  }

  .semester-block {
    break-inside: avoid;
    page-break-inside: avoid;
  }
}
</style>
