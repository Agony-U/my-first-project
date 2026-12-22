<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Download, Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { byDepartment, byClass, course as courseApi } from '@/api/stats'
import type { DepartmentStats, ClassStats, CourseStats } from '@/api/stats'
import { list as classList } from '@/api/class'
import type { ClassInfo } from '@/api/class'
import { list as tcList } from '@/api/teachingClass'
import type { TeachingClassView } from '@/api/teachingClass'
import { exportClassGrades } from '@/api/export'
import Histogram from '@/components/charts/Histogram.vue'
import BarRank from '@/components/charts/BarRank.vue'
import PieRate from '@/components/charts/PieRate.vue'
import { formatScore } from '@/utils/format'

const tab = ref('department')
const loading = ref(false)
const departments = ref<DepartmentStats[]>([])
const classOptions = ref<ClassInfo[]>([])
const tcOptions = ref<TeachingClassView[]>([])

const classId = ref<number | null>(null)
const classStats = ref<ClassStats | null>(null)
const classLoading = ref(false)
let classSeq = 0

const tcId = ref<number | null>(null)
const courseStats = ref<CourseStats | null>(null)
const courseLoading = ref(false)
let courseSeq = 0
const exporting = ref(false)
let reqSeq = 0

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    // 参考目录（班级/教学班列表）与学院统计独立加载，互不拖累
    const [depRes, classRes, tcRes] = await Promise.allSettled([
      byDepartment(),
      classList({ page: 1, size: 100 }),
      tcList({ page: 1, size: 100 }),
    ])
    if (seq !== reqSeq) return
    if (depRes.status === 'fulfilled') departments.value = depRes.value
    if (classRes.status === 'fulfilled') {
      classOptions.value = classRes.value.records
      if (classId.value == null && classOptions.value.length) {
        classId.value = classOptions.value[0].id
      }
    }
    if (tcRes.status === 'fulfilled') {
      tcOptions.value = tcRes.value.records
      if (tcId.value == null && tcOptions.value.length) {
        tcId.value = tcOptions.value[0].id
      }
    }
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

async function loadClassStats() {
  if (classId.value == null) {
    classStats.value = null
    return
  }
  const seq = ++classSeq
  classLoading.value = true
  try {
    const data = await byClass(classId.value)
    if (seq !== classSeq) return
    classStats.value = data
  } catch {
    // 拦截器已提示；保留旧数据不清空
  } finally {
    if (seq === classSeq) classLoading.value = false
  }
}

async function loadCourseStats() {
  if (tcId.value == null) {
    courseStats.value = null
    return
  }
  const seq = ++courseSeq
  courseLoading.value = true
  try {
    const data = await courseApi(tcId.value)
    if (seq !== courseSeq) return
    courseStats.value = data
  } catch {
    // 拦截器已提示；保留旧数据不清空
  } finally {
    if (seq === courseSeq) courseLoading.value = false
  }
}

watch(classId, loadClassStats)
watch(tcId, loadCourseStats)
onMounted(load)

const deptBarItems = computed(() =>
  departments.value
    .filter((d) => d.avgScore != null)
    .map((d) => ({ name: d.departmentName, value: d.avgScore as number })),
)

const rankBarItems = computed(() =>
  (classStats.value?.ranking ?? []).map((r) => ({
    name: r.studentNo + ' ' + r.name,
    value: r.gpa,
  })),
)

const courseTotal = computed(() =>
  (courseStats.value?.distribution ?? []).reduce((s, b) => s + b.count, 0),
)
const coursePass = computed(() =>
  (courseStats.value?.distribution ?? [])
    .filter((b) => b.label !== '<60')
    .reduce((s, b) => s + b.count, 0),
)
const coursePieItems = computed(() => [
  { name: '及格', value: coursePass.value },
  { name: '不及格', value: courseTotal.value - coursePass.value },
])

function rateText(value: number | null | undefined): string {
  return value == null ? '—' : value + '%'
}

function tcLabel(tc: TeachingClassView): string {
  return tc.courseName + '（' + tc.courseCode + '）· ' + tc.semesterName + ' · ' + tc.teacherName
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
  <div class="school-stats-page">
    <div class="toolbar">
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">统计口径：仅已发布成绩；补考通过按 60 计；重修取最高一次；率为百分比</span>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="学院统计" name="department">
        <div v-loading="loading">
          <div class="table-scroll">
            <el-table :data="departments" row-key="departmentId" border stripe>
              <el-table-column prop="departmentName" label="学院" min-width="180" show-overflow-tooltip />
              <el-table-column prop="studentCount" label="学生数" width="90" align="center" />
              <el-table-column prop="gradeCount" label="已发布成绩数" width="120" align="center" />
              <el-table-column label="平均分" width="100" align="center">
                <template #default="{ row }">{{ formatScore(row.avgScore) }}</template>
              </el-table-column>
              <el-table-column label="及格率" width="100" align="center">
                <template #default="{ row }">{{ rateText(row.passRate) }}</template>
              </el-table-column>
              <el-table-column label="平均 GPA" width="100" align="center">
                <template #default="{ row }">{{ formatScore(row.avgGpa) }}</template>
              </el-table-column>
              <template #empty>
                <el-empty description="暂无学院数据" :image-size="80" />
              </template>
            </el-table>
          </div>
          <el-card shadow="never" class="chart-card">
            <div class="chart-scroll">
              <BarRank v-if="deptBarItems.length" :items="deptBarItems" title="各学院平均分" value-name="平均分" />
              <el-empty v-else description="暂无已发布成绩，无法统计学院平均分" :image-size="80" />
            </div>
          </el-card>
        </div>
      </el-tab-pane>

      <el-tab-pane label="班级统计" name="class">
        <div class="picker-row">
          <span class="picker-label">选择班级：</span>
          <el-select v-model="classId" filterable placeholder="请选择班级" class="picker-select">
            <el-option v-for="c in classOptions" :key="c.id" :label="c.name + '（' + c.grade + '级）'" :value="c.id" />
          </el-select>
        </div>
        <div v-loading="classLoading">
          <template v-if="classStats">
            <el-descriptions :column="2" border size="small" class="summary">
              <el-descriptions-item label="班级">{{ classStats.className }}</el-descriptions-item>
              <el-descriptions-item label="班级人数">{{ classStats.studentCount }}</el-descriptions-item>
              <el-descriptions-item label="参与排名">
                {{ classStats.ranking.length }} / {{ classStats.studentCount }} 人
              </el-descriptions-item>
            </el-descriptions>
            <el-alert
              class="ranking-tip"
              type="info"
              :closable="false"
              show-icon
              :title="`GPA 排名仅统计已有已发布成绩的学生：当前 ${classStats.ranking.length} / ${classStats.studentCount} 人参与；暂无成绩的学生不列名次，也不按 0 分占位。`"
            />
            <el-row :gutter="12" class="chart-row">
              <el-col :xs="24" :md="12">
                <el-card shadow="never" class="chart-card">
                  <div class="chart-scroll">
                    <BarRank v-if="rankBarItems.length" :items="rankBarItems" title="学生 GPA 排名" value-name="GPA" />
                    <el-empty v-else description="暂无排名数据" :image-size="80" />
                  </div>
                </el-card>
              </el-col>
              <el-col :xs="24" :md="12">
                <el-card shadow="never" class="chart-card">
                  <div class="chart-scroll">
                    <Histogram :data="classStats.distribution" title="班级分数分布" />
                  </div>
                </el-card>
              </el-col>
            </el-row>
            <div class="table-scroll">
              <el-table :data="classStats.ranking" row-key="studentId" border stripe>
                <el-table-column prop="rank" label="名次" width="70" align="center" />
                <el-table-column prop="studentNo" label="学号" width="130" />
                <el-table-column prop="name" label="姓名" width="110" />
                <el-table-column label="GPA" width="100" align="center">
                  <template #default="{ row }">{{ formatScore(row.gpa) }}</template>
                </el-table-column>
                <el-table-column label="已获学分" width="100" align="center">
                  <template #default="{ row }">{{ formatScore(row.earnedCredits) }}</template>
                </el-table-column>
                <template #empty>
                  <el-empty
                    :description="classStats.studentCount === 0 ? '该班级暂无学生' : '该班级暂无已发布成绩'"
                    :image-size="80"
                  />
                </template>
              </el-table>
            </div>
          </template>
          <el-empty v-else-if="!classLoading" description="请选择班级查看统计" :image-size="80" />
        </div>
      </el-tab-pane>

      <el-tab-pane label="课程统计" name="course">
        <div class="picker-row">
          <span class="picker-label">选择教学班：</span>
          <el-select v-model="tcId" filterable placeholder="请选择教学班" class="picker-select wide">
            <el-option v-for="tc in tcOptions" :key="tc.id" :label="tcLabel(tc)" :value="tc.id" />
          </el-select>
          <el-button type="primary" :icon="Download" :loading="exporting" :disabled="tcId == null" @click="doExport">
            导出成绩表
          </el-button>
        </div>
        <div v-loading="courseLoading">
          <template v-if="courseStats">
            <el-row :gutter="12" class="stat-cards">
              <el-col :xs="12" :md="6">
                <el-card shadow="never" class="stat-card">
                  <div class="stat-label">已发布成绩数</div>
                  <div class="stat-value">{{ courseStats.gradedCount }}</div>
                </el-card>
              </el-col>
              <el-col :xs="12" :md="6">
                <el-card shadow="never" class="stat-card">
                  <div class="stat-label">平均分</div>
                  <div class="stat-value">{{ formatScore(courseStats.avgScore) }}</div>
                </el-card>
              </el-col>
              <el-col :xs="12" :md="6">
                <el-card shadow="never" class="stat-card">
                  <div class="stat-label">及格率</div>
                  <div class="stat-value">{{ rateText(courseStats.passRate) }}</div>
                </el-card>
              </el-col>
              <el-col :xs="12" :md="6">
                <el-card shadow="never" class="stat-card">
                  <div class="stat-label">优秀率（≥90）</div>
                  <div class="stat-value">{{ rateText(courseStats.excellentRate) }}</div>
                </el-card>
              </el-col>
            </el-row>
            <el-row :gutter="12" class="chart-row">
              <el-col :xs="24" :md="12">
                <el-card shadow="never" class="chart-card">
                  <div class="chart-scroll">
                    <Histogram :data="courseStats.distribution" title="课程分数分布" />
                  </div>
                </el-card>
              </el-col>
              <el-col :xs="24" :md="12">
                <el-card shadow="never" class="chart-card">
                  <div class="chart-scroll">
                    <PieRate v-if="courseTotal > 0" :data="coursePieItems" title="课程及格率" :colors="['#52c41a', '#f5222d']" />
                    <el-empty v-else description="该教学班暂无已发布成绩" :image-size="80" />
                  </div>
                </el-card>
              </el-col>
            </el-row>
          </template>
          <el-empty v-else-if="!courseLoading" description="请选择教学班查看统计" :image-size="80" />
        </div>
      </el-tab-pane>
    </el-tabs>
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
  width: 240px;
  max-width: 100%;
}

.picker-select.wide {
  width: 420px;
}

.summary {
  margin-bottom: 12px;
}

.ranking-tip {
  margin-bottom: 12px;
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

.chart-card {
  margin-bottom: 12px;
}

.chart-card :deep(.el-card__body) {
  padding: 12px;
}

/* 375px 窄屏：图表与表格横滑，不撑破布局 */
.chart-scroll,
.table-scroll {
  overflow-x: auto;
}
</style>
