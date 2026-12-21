<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Download, Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { course as courseApi } from '@/api/stats'
import type { CourseStats } from '@/api/stats'
import { my as myClassesApi } from '@/api/teachingClass'
import type { TeachingClassView } from '@/api/teachingClass'
import { page as gradePage } from '@/api/grade'
import type { GradeView } from '@/types/grade'
import { exportClassGrades } from '@/api/export'
import Histogram from '@/components/charts/Histogram.vue'
import PieRate from '@/components/charts/PieRate.vue'
import { formatScore } from '@/utils/format'

const classes = ref<TeachingClassView[]>([])
const listLoading = ref(false)
const tcId = ref<number | null>(null)
const stats = ref<CourseStats | null>(null)
const grades = ref<GradeView[]>([])
const detailLoading = ref(false)
const exporting = ref(false)
let listSeq = 0
let detailSeq = 0

async function loadClasses() {
  const seq = ++listSeq
  listLoading.value = true
  try {
    const data = await myClassesApi()
    if (seq !== listSeq) return
    classes.value = data
    if (tcId.value == null && data.length) {
      tcId.value = data[0].id
    }
  } catch {
    // 拦截器已提示
  } finally {
    if (seq === listSeq) listLoading.value = false
  }
}

async function loadDetail() {
  if (tcId.value == null) {
    stats.value = null
    grades.value = []
    return
  }
  const seq = ++detailSeq
  detailLoading.value = true
  try {
    // 统计与成绩明细独立加载：任一失败不影响另一块展示
    const [statsRes, gradesRes] = await Promise.allSettled([
      courseApi(tcId.value),
      gradePage({ page: 1, size: 100, teachingClassId: tcId.value, status: 'PUBLISHED' }),
    ])
    if (seq !== detailSeq) return
    if (statsRes.status === 'fulfilled') stats.value = statsRes.value
    if (gradesRes.status === 'fulfilled') grades.value = gradesRes.value.records
  } finally {
    if (seq === detailSeq) detailLoading.value = false
  }
}

watch(tcId, loadDetail)
onMounted(loadClasses)

const totalGraded = computed(() => (stats.value?.distribution ?? []).reduce((s, b) => s + b.count, 0))
const passCount = computed(() =>
  (stats.value?.distribution ?? []).filter((b) => b.label !== '<60').reduce((s, b) => s + b.count, 0),
)
const pieItems = computed(() => [
  { name: '及格', value: passCount.value },
  { name: '不及格', value: totalGraded.value - passCount.value },
])

interface RankRow {
  rank: number
  studentNo: string
  studentName: string
  effectiveTotal: number | null
  effectivePoint: number | null
  isRetake: number
  makeupPassed: boolean
}

// 教师端无 GPA 排名统计端点（/stats/by-class 仅 ADMIN）：以已发布成绩的有效总分降序展示名次
const ranking = computed<RankRow[]>(() => {
  const sorted = [...grades.value].sort((a, b) => {
    const av = a.effectiveTotal ?? -1
    const bv = b.effectiveTotal ?? -1
    if (bv !== av) return bv - av
    return (a.studentNo ?? '').localeCompare(b.studentNo ?? '')
  })
  return sorted.map((g, i) => ({
    rank: i + 1,
    studentNo: g.studentNo ?? '—',
    studentName: g.studentName ?? '—',
    effectiveTotal: g.effectiveTotal,
    effectivePoint: g.effectivePoint,
    isRetake: g.isRetake,
    makeupPassed: g.isMakeupPassed === 1,
  }))
})

function rateText(value: number | null | undefined): string {
  return value == null ? '—' : value + '%'
}

function tcLabel(tc: TeachingClassView): string {
  return tc.courseName + '（' + tc.courseCode + '）· ' + tc.semesterName
}

async function doExport() {
  if (tcId.value == null) return
  exporting.value = true
  try {
    await exportClassGrades(tcId.value)
    ElMessage.success('班级成绩表已开始下载')
  } catch {
    // 错误提示由 http 拦截器统一处理（含 blob JSON 容错）
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <div class="class-stats-page">
    <div class="toolbar">
      <el-button :icon="Refresh" :loading="listLoading" @click="loadClasses">刷新</el-button>
      <span class="toolbar-tip">统计口径：仅已发布成绩；补考通过按 60 计；名次按有效总分降序</span>
    </div>

    <template v-if="classes.length">
      <div class="picker-row">
        <span class="picker-label">我的教学班：</span>
        <el-select v-model="tcId" filterable placeholder="请选择教学班" class="picker-select">
          <el-option v-for="tc in classes" :key="tc.id" :label="tcLabel(tc)" :value="tc.id" />
        </el-select>
        <el-button type="primary" :icon="Download" :loading="exporting" :disabled="tcId == null" @click="doExport">
          导出成绩表
        </el-button>
      </div>

      <div v-loading="detailLoading">
        <template v-if="stats">
          <el-row :gutter="12" class="stat-cards">
            <el-col :xs="12" :md="6">
              <el-card shadow="never" class="stat-card">
                <div class="stat-label">已发布成绩数</div>
                <div class="stat-value">{{ stats.gradedCount }}</div>
              </el-card>
            </el-col>
            <el-col :xs="12" :md="6">
              <el-card shadow="never" class="stat-card">
                <div class="stat-label">平均分</div>
                <div class="stat-value">{{ formatScore(stats.avgScore) }}</div>
              </el-card>
            </el-col>
            <el-col :xs="12" :md="6">
              <el-card shadow="never" class="stat-card">
                <div class="stat-label">及格率</div>
                <div class="stat-value">{{ rateText(stats.passRate) }}</div>
              </el-card>
            </el-col>
            <el-col :xs="12" :md="6">
              <el-card shadow="never" class="stat-card">
                <div class="stat-label">优秀率（≥90）</div>
                <div class="stat-value">{{ rateText(stats.excellentRate) }}</div>
              </el-card>
            </el-col>
          </el-row>

          <el-row :gutter="12" class="chart-row">
            <el-col :xs="24" :md="12">
              <el-card shadow="never" class="chart-card">
                <div class="chart-scroll">
                  <Histogram :data="stats.distribution" title="分数分布" />
                </div>
              </el-card>
            </el-col>
            <el-col :xs="24" :md="12">
              <el-card shadow="never" class="chart-card">
                <div class="chart-scroll">
                  <PieRate v-if="totalGraded > 0" :data="pieItems" title="及格率" :colors="['#52c41a', '#f5222d']" />
                  <el-empty v-else description="该教学班暂无已发布成绩" :image-size="80" />
                </div>
              </el-card>
            </el-col>
          </el-row>
        </template>

        <div class="table-scroll">
          <el-table :data="ranking" row-key="studentNo" border stripe>
            <el-table-column prop="rank" label="名次" width="70" align="center" />
            <el-table-column prop="studentNo" label="学号" width="130" />
            <el-table-column prop="studentName" label="姓名" width="110" />
            <el-table-column label="有效总分" width="100" align="center">
              <template #default="{ row }">{{ formatScore(row.effectiveTotal) }}</template>
            </el-table-column>
            <el-table-column label="绩点" width="90" align="center">
              <template #default="{ row }">{{ formatScore(row.effectivePoint) }}</template>
            </el-table-column>
            <el-table-column label="备注" min-width="120" align="center">
              <template #default="{ row }">
                <el-tag v-if="row.makeupPassed" type="success" size="small">补考60</el-tag>
                <el-tag v-if="row.isRetake === 1" type="warning" size="small" class="retake-tag">重修</el-tag>
                <span v-if="!row.makeupPassed && row.isRetake !== 1" class="muted">—</span>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty description="该教学班暂无已发布成绩" :image-size="80" />
            </template>
          </el-table>
        </div>
      </div>
    </template>
    <el-empty v-else-if="!listLoading" description="暂无教学班，请先由教务创建教学班" :image-size="100" />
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

.picker-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.picker-label {
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.picker-select {
  width: 360px;
  max-width: 100%;
}

.stat-cards {
  margin-bottom: 12px;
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

.chart-row {
  row-gap: 12px;
  margin-bottom: 12px;
}

.chart-card :deep(.el-card__body) {
  padding: 12px;
}

.retake-tag {
  margin-left: 6px;
}

.muted {
  color: var(--el-text-color-secondary);
}

/* 375px 窄屏：图表与表格横滑，不撑破布局 */
.chart-scroll,
.table-scroll {
  overflow-x: auto;
}
</style>