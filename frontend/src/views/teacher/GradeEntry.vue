<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Refresh } from '@element-plus/icons-vue'
import { page as gradePage, saveDraft, submit, makeup } from '@/api/grade'
import type { Grade, GradeStatus, GradeView } from '@/types/grade'
import { GRADE_STATUS_LABELS, GRADE_STATUS_TAG_TYPES } from '@/types/grade'
import { my as myClassesApi, formatClassTime } from '@/api/teachingClass'
import type { TeachingClassView } from '@/api/teachingClass'
import { list as courseList } from '@/api/course'
import type { Course } from '@/api/course'
import { formatScore, formatWeeks } from '@/utils/format'

const route = useRoute()
const router = useRouter()

// query.teachingClassId 解析：非法/缺失 → null，页面给出引导而非报错
const teachingClassId = computed<number | null>(() => {
  const n = Number(route.query.teachingClassId)
  return Number.isInteger(n) && n > 0 ? n : null
})

/** 可编辑行：GradeView + 三个编辑缓冲（仅 DRAFT 可改）+ 行级操作 loading。 */
interface GradeRow extends GradeView {
  editUsual: number | null
  editExperiment: number | null
  editFinal: number | null
  acting: boolean
}

const rows = ref<GradeRow[]>([])
const classInfo = ref<TeachingClassView | null>(null)
const course = ref<Course | null>(null)
const loading = ref(false)
let reqSeq = 0

function toRow(v: GradeView): GradeRow {
  return { ...v, editUsual: v.usualScore, editExperiment: v.experimentScore, editFinal: v.finalScore, acting: false }
}

// 成绩表必须取齐整个教学班：后端单页上限 100，超过 100 人的班级不能只看首页（否则第 101 人起无法录入/提交）。
// 后端按 id 倒序稳定排序，逐页累加到 total 或不足一页即停。
const GRADE_PAGE_SIZE = 100
async function fetchClassGrades(tcId: number): Promise<GradeView[]> {
  const all: GradeView[] = []
  let pageNo = 1
  while (true) {
    const data = await gradePage({ page: pageNo, size: GRADE_PAGE_SIZE, teachingClassId: tcId })
    all.push(...data.records)
    // 不足一页必是最后一页；records 为空也停，避免数据变化时死循环
    if (data.records.length === 0 || data.records.length < GRADE_PAGE_SIZE || all.length >= data.total) {
      break
    }
    pageNo++
  }
  return all
}

async function load() {
  const tcId = teachingClassId.value
  if (tcId == null) return
  const seq = ++reqSeq
  loading.value = true
  try {
    // 核心成绩表与参考数据（教学班/课程权重）独立加载：参考端点失败不清空成绩表（去掉全有全无放大器）
    const [gradeRes, classRes, courseRes] = await Promise.allSettled([
      fetchClassGrades(tcId),
      myClassesApi(),
      courseList({ page: 1, size: 100 }),
    ])
    if (seq !== reqSeq) return
    if (gradeRes.status === 'fulfilled') rows.value = gradeRes.value.map(toRow)
    if (classRes.status === 'fulfilled') classInfo.value = classRes.value.find((c) => c.id === tcId) ?? null
    const courseId = classInfo.value?.courseId ?? rows.value[0]?.courseId ?? null
    if (courseRes.status === 'fulfilled') course.value = courseRes.value.records.find((c) => c.id === courseId) ?? null
    // 任一失败拦截器已提示（越权 403 / 未登录 401 等）；课程权重未取到时输入禁用，安全降级
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

const usualWeight = computed(() => course.value?.usualWeight ?? null)
const experimentWeight = computed(() => course.value?.experimentWeight ?? null)
const finalWeight = computed(() => course.value?.finalWeight ?? null)

function isDraft(row: GradeRow): boolean {
  return row.status === 'DRAFT'
}

// slot row 为 any：经类型化助手索引状态映射
function gradeStatusLabel(s: GradeStatus): string {
  return GRADE_STATUS_LABELS[s]
}
function gradeStatusTag(s: GradeStatus): 'info' | 'warning' | 'success' {
  return GRADE_STATUS_TAG_TYPES[s]
}

// 权重 0 列禁用免填；课程权重未取到前也禁用，避免误录
function usualDisabled(row: GradeRow): boolean {
  return loading.value || writeInProgress() || !isDraft(row) || course.value == null || usualWeight.value === 0
}
function experimentDisabled(row: GradeRow): boolean {
  return loading.value || writeInProgress() || !isDraft(row) || course.value == null || experimentWeight.value === 0
}
function finalDisabled(row: GradeRow): boolean {
  return loading.value || writeInProgress() || !isDraft(row) || course.value == null || finalWeight.value === 0
}

/**
 * 总分即时预览：与后端 GradeCalc.totalOf 同式 Σ(分数×权重)/100，HALF_UP 保留 1 位。
 * 整数算法避免浮点误差：分数×10 取整后乘权重求和，再 /100 四舍五入 /10。
 * 权重>0 的必录项未齐 → null（显示「—」）。
 */
function previewTotal(row: GradeRow): number | null {
  const c = course.value
  if (!c) return null
  const items: [number | null, number][] = [
    [row.editUsual, c.usualWeight],
    [row.editExperiment, c.experimentWeight],
    [row.editFinal, c.finalWeight],
  ]
  let sum10 = 0
  for (const [score, weight] of items) {
    if (weight <= 0) continue
    if (score == null) return null
    sum10 += Math.round(score * 10) * weight
  }
  return Math.round(sum10 / 100) / 10
}

function totalText(row: GradeRow): string {
  if (!isDraft(row)) return formatScore(row.totalScore)
  const p = previewTotal(row)
  return p == null ? '—' : p.toFixed(1)
}

// 提交前校验：权重>0 的必录项须齐全（与后端 requireComplete 一致）
function missingRequired(row: GradeRow): string[] {
  const c = course.value
  if (!c) return ['课程权重未加载']
  const missing: string[] = []
  if (c.usualWeight > 0 && row.editUsual == null) missing.push('平时')
  if (c.experimentWeight > 0 && row.editExperiment == null) missing.push('实验')
  if (c.finalWeight > 0 && row.editFinal == null) missing.push('期末')
  return missing
}

// 权重 0 项传 null（后端 normalize 亦会归一化）
function scoreDto(row: GradeRow) {
  return {
    usualScore: usualWeight.value === 0 ? null : row.editUsual,
    experimentScore: experimentWeight.value === 0 ? null : row.editExperiment,
    finalScore: finalWeight.value === 0 ? null : row.editFinal,
  }
}

// 用后端返回的 Grade 实体合并该行（刷新该行），并重置编辑缓冲；不影响其他行未保存的编辑
function mergeGrade(row: GradeRow, g: Grade) {
  Object.assign(row, g)
  row.editUsual = g.usualScore
  row.editExperiment = g.experimentScore
  row.editFinal = g.finalScore
}

// 补考后 effectiveTotal/effectivePoint 是 GradeView 的计算字段（Grade 实体不含）：
// 重拉本班成绩页仅刷新该行，避免有效总分显示陈旧；不影响其他行未保存的编辑
async function refreshRow(rowId: number) {
  const tcId = teachingClassId.value
  if (tcId == null) return
  try {
    const all = await fetchClassGrades(tcId)
    // 若请求期间已切换教学班，不把旧班数据写回新班
    if (teachingClassId.value !== tcId) return
    const fresh = all.find((r) => r.id === rowId)
    const row = rows.value.find((r) => r.id === rowId)
    if (fresh && row) {
      Object.assign(row, fresh)
      row.editUsual = fresh.usualScore
      row.editExperiment = fresh.experimentScore
      row.editFinal = fresh.finalScore
    }
  } catch {
    // 拦截器已提示；可手动刷新
  }
}

async function saveRow(row: GradeRow) {
  if (writeInProgress() || loading.value) return
  row.acting = true
  try {
    const g = await saveDraft(row.id, scoreDto(row))
    mergeGrade(row, g)
    ElMessage.success(`「${row.studentName ?? row.studentNo}」草稿已保存`)
  } catch {
    // 拦截器已提示
  } finally {
    row.acting = false
  }
}

// 编辑缓冲与服务端已存值是否不一致（脏行）
function isDirty(row: GradeRow): boolean {
  return row.editUsual !== row.usualScore || row.editExperiment !== row.experimentScore || row.editFinal !== row.finalScore
}
const dirtyRows = computed(() => rows.value.filter(isDirty))

// 离开/刷新/切换教学班前确认：避免未保存的编辑静默丢失
async function confirmDiscard(actionLabel: string): Promise<boolean> {
  const count = dirtyRows.value.length
  if (count === 0) return true
  try {
    await ElMessageBox.confirm(
      `当前有 ${count} 条成绩已修改但尚未保存，${actionLabel}将丢弃这些修改。是否继续？`,
      '有未保存的修改',
      { type: 'warning', confirmButtonText: '放弃修改并继续', cancelButtonText: '继续编辑' },
    )
    return true
  } catch {
    return false // 取消或关闭弹窗：留在本页继续编辑
  }
}

const savingAll = ref(false)

/** 逐行保存当前所有已修改的草稿（不提交），逐条汇总成功/失败。 */
async function saveAllDirty() {
  if (writeInProgress() || loading.value) return
  const dirty = dirtyRows.value.filter(isDraft)
  if (dirty.length === 0) {
    ElMessage.info('没有需要保存的草稿修改')
    return
  }
  savingAll.value = true
  let ok = 0
  let fail = 0
  try {
    for (const row of dirty) {
      row.acting = true
      try {
        const g = await saveDraft(row.id, scoreDto(row))
        mergeGrade(row, g)
        ok++
      } catch {
        fail++
      } finally {
        row.acting = false
      }
    }
  } finally {
    savingAll.value = false
  }
  if (fail > 0) {
    ElMessage.warning(`保存完成：成功 ${ok} 条，失败 ${fail} 条；失败行仍保留修改，可重试`)
  } else {
    ElMessage.success(`已保存 ${ok} 条草稿修改`)
  }
}

async function reloadGrades() {
  if (writeInProgress()) {
    ElMessage.warning('成绩正在保存或提交中，请等待操作完成后再刷新')
    return
  }
  if (!(await confirmDiscard('刷新成绩表'))) return
  await load()
}

async function submitRow(row: GradeRow) {
  if (writeInProgress() || loading.value) return
  const missing = missingRequired(row)
  if (missing.length > 0) {
    ElMessage.warning(`「${row.studentName ?? row.studentNo}」的${missing.join('、')}成绩未录入，无法提交`)
    return
  }
  row.acting = true
  try {
    // 先存后提：脏行（编辑未保存）先 PUT 当前缓冲再提交，保证提交值=预览值（所见即所提交）
    if (isDirty(row)) {
      const saved = await saveDraft(row.id, scoreDto(row))
      mergeGrade(row, saved)
    }
    const g = await submit(row.id)
    mergeGrade(row, g)
    ElMessage.success(`「${row.studentName ?? row.studentNo}」已提交，等待教务审核`)
  } catch {
    // 拦截器已提示
  } finally {
    row.acting = false
  }
}

// 批量提交：逐条 POST 已录全的 DRAFT 行，汇总成功/失败（后端无批量端点）
const draftRows = computed(() => rows.value.filter(isDraft))
const batchSubmitting = ref(false)

async function batchSubmit() {
  if (writeInProgress() || loading.value) return
  const complete = draftRows.value.filter((r) => missingRequired(r).length === 0)
  if (complete.length === 0) {
    ElMessage.warning('没有可提交的草稿成绩（需先录全权重>0 的分数项）')
    return
  }
  const skipped = draftRows.value.length - complete.length
  try {
    await ElMessageBox.confirm(
      `将提交 ${complete.length} 条已录全的草稿成绩${skipped > 0 ? `（另有 ${skipped} 条未录全，将跳过）` : ''}，提交后进入教务审核。是否继续？`,
      '批量提交',
      { type: 'warning', confirmButtonText: '提交', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  if (writeInProgress() || loading.value) return
  batchSubmitting.value = true
  let ok = 0
  let fail = 0
  try {
    for (const row of complete) {
      row.acting = true
      try {
        // 先存后提：与单行提交一致，脏行先保存缓冲再提交
        if (isDirty(row)) {
          const saved = await saveDraft(row.id, scoreDto(row))
          mergeGrade(row, saved)
        }
        const g = await submit(row.id)
        mergeGrade(row, g)
        ok++
      } catch {
        fail++
      } finally {
        row.acting = false
      }
    }
  } finally {
    batchSubmitting.value = false
  }
  const message = `批量提交完成：成功 ${ok} 条${fail > 0 ? `，失败 ${fail} 条` : ''}${skipped > 0 ? `，跳过 ${skipped} 条未录全的草稿` : ''}`
  if (fail > 0) ElMessage.warning(message)
  else ElMessage.success(message)
}

// 补考对话框：仅 PUBLISHED 且原始总分<60 可录入
const makeupVisible = ref(false)
const makeupRow = ref<GradeRow | null>(null)
const makeupScore = ref<number | null>(null)
const makeupSubmitting = ref(false)

function canMakeup(row: GradeRow): boolean {
  return row.status === 'PUBLISHED' && row.totalScore != null && row.totalScore < 60
}

function openMakeup(row: GradeRow) {
  if (writeInProgress() || loading.value) return
  makeupRow.value = row
  makeupScore.value = row.makeupScore
  makeupVisible.value = true
}

async function confirmMakeup() {
  const row = makeupRow.value
  if (!row || writeInProgress() || loading.value) return
  if (makeupScore.value == null) {
    ElMessage.warning('请输入补考成绩')
    return
  }
  makeupSubmitting.value = true
  try {
    const g = await makeup(row.id, { makeupScore: makeupScore.value })
    mergeGrade(row, g)
    makeupVisible.value = false
    await refreshRow(row.id)
    ElMessage.success(g.isMakeupPassed === 1 ? '补考成绩已录入，补考通过（有效总分按 60 计）' : '补考成绩已录入，未达及格线')
  } catch {
    // 拦截器已提示
  } finally {
    makeupSubmitting.value = false
  }
}

function backToClasses() {
  void router.push('/teacher/my-classes')
}

// 写入进行中时禁止刷新/切换/离开，避免半途操作与路由切换交错
function writeInProgress(): boolean {
  return savingAll.value || batchSubmitting.value || makeupSubmitting.value || rows.value.some((r) => r.acting)
}

function beforeUnloadHandler(event: BeforeUnloadEvent) {
  if (dirtyRows.value.length === 0 && !writeInProgress()) return
  event.preventDefault()
  event.returnValue = ''
}
onMounted(() => window.addEventListener('beforeunload', beforeUnloadHandler))
onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnloadHandler))

onBeforeRouteLeave(() => {
  if (writeInProgress()) {
    ElMessage.warning('成绩正在保存或提交中，请等待操作完成后再离开')
    return false
  }
  return confirmDiscard('离开本页')
})

onBeforeRouteUpdate((to, from) => {
  if (to.query.teachingClassId === from.query.teachingClassId) return true
  if (writeInProgress()) {
    ElMessage.warning('成绩正在保存或提交中，请等待操作完成后再切换教学班')
    return false
  }
  return confirmDiscard('切换教学班')
})

watch(teachingClassId, (tcId) => {
  // 旧班 query 被替换后立即清场，不能在新 query 下仍显示或误编旧班成绩；确认已由 onBeforeRouteUpdate 完成
  reqSeq++
  rows.value = []
  classInfo.value = null
  course.value = null
  loading.value = false
  makeupVisible.value = false
  makeupRow.value = null
  if (tcId != null) void load()
})
</script>

<template>
  <div class="grade-entry-page">
    <template v-if="teachingClassId != null">
      <div class="entry-header">
        <el-button :icon="ArrowLeft" @click="backToClasses">返回我的教学班</el-button>
        <div v-if="classInfo" class="entry-title">
          <span class="course-name">{{ classInfo.courseName }}（{{ classInfo.courseCode }}）</span>
          <span class="class-meta">
            {{ classInfo.semesterName }} · {{ formatClassTime(classInfo.dayOfWeek, classInfo.startSection, classInfo.endSection) }}
            {{ formatWeeks(classInfo.weeks) }} · {{ classInfo.location }}
          </span>
        </div>
        <div class="header-actions">
          <span v-if="rows.length > 0 && !loading" class="row-count">本班 {{ rows.length }} 人</span>
          <el-button
            v-if="dirtyRows.length > 0 && !loading"
            type="warning"
            plain
            :loading="savingAll"
            :disabled="writeInProgress() || loading"
            @click="saveAllDirty"
          >保存全部修改（{{ dirtyRows.length }}）</el-button>
          <el-button
            v-if="draftRows.length > 0"
            type="primary"
            :loading="batchSubmitting"
            :disabled="writeInProgress() || loading"
            @click="batchSubmit"
          >批量提交</el-button>
          <el-button
            :icon="Refresh"
            :loading="loading"
            :disabled="writeInProgress() || loading"
            @click="reloadGrades"
          >刷新</el-button>
        </div>
      </div>

      <div v-if="course" class="weight-bar">
        <span class="weight-label">成绩权重：</span>
        <el-tag size="small" :type="course.usualWeight > 0 ? 'primary' : 'info'">
          平时 {{ course.usualWeight }}%{{ course.usualWeight === 0 ? '（免填）' : '' }}
        </el-tag>
        <el-tag size="small" :type="course.experimentWeight > 0 ? 'primary' : 'info'">
          实验 {{ course.experimentWeight }}%{{ course.experimentWeight === 0 ? '（免填）' : '' }}
        </el-tag>
        <el-tag size="small" :type="course.finalWeight > 0 ? 'primary' : 'info'">
          期末 {{ course.finalWeight }}%{{ course.finalWeight === 0 ? '（免填）' : '' }}
        </el-tag>
        <span class="weight-tip">总分 = Σ(分数×权重)/100，保留 1 位小数；草稿行「总分」列为即时预览</span>
      </div>

      <el-alert
        v-if="dirtyRows.length > 0 && !loading"
        class="dirty-alert"
        type="warning"
        :closable="false"
        show-icon
        :title="`有 ${dirtyRows.length} 条成绩已修改但尚未保存；可点「保存全部修改」或逐行保存。刷新、切换教学班或离开本页前会提醒确认。`"
      />

      <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
        <el-table-column prop="studentNo" label="学号" width="115" />
        <el-table-column label="姓名" width="100">
          <template #default="{ row }">
            {{ row.studentName ?? '—' }}
            <el-tag v-if="row.isRetake === 1" type="warning" size="small" class="row-tag">重修</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="平时" width="140">
          <template #default="{ row }">
            <el-input-number
              v-model="row.editUsual"
              :min="0"
              :max="100"
              :step="0.5"
              :precision="1"
              :disabled="usualDisabled(row)"
              :placeholder="usualWeight === 0 ? '免填' : '0-100'"
              controls-position="right"
              class="score-input"
            />
          </template>
        </el-table-column>
        <el-table-column label="实验" width="140">
          <template #default="{ row }">
            <el-input-number
              v-model="row.editExperiment"
              :min="0"
              :max="100"
              :step="0.5"
              :precision="1"
              :disabled="experimentDisabled(row)"
              :placeholder="experimentWeight === 0 ? '免填' : '0-100'"
              controls-position="right"
              class="score-input"
            />
          </template>
        </el-table-column>
        <el-table-column label="期末" width="140">
          <template #default="{ row }">
            <el-input-number
              v-model="row.editFinal"
              :min="0"
              :max="100"
              :step="0.5"
              :precision="1"
              :disabled="finalDisabled(row)"
              :placeholder="finalWeight === 0 ? '免填' : '0-100'"
              controls-position="right"
              class="score-input"
            />
          </template>
        </el-table-column>
        <el-table-column label="总分" width="90" align="center">
          <template #default="{ row }">{{ totalText(row) }}</template>
        </el-table-column>
        <el-table-column label="绩点" width="80" align="center">
          <template #default="{ row }">{{ formatScore(row.gradePoint) }}</template>
        </el-table-column>
        <el-table-column label="有效总分" width="90" align="center">
          <template #default="{ row }">
            {{ row.status === 'PUBLISHED' ? formatScore(row.effectiveTotal) : '—' }}
          </template>
        </el-table-column>
        <el-table-column label="有效绩点" width="90" align="center">
          <template #default="{ row }">
            {{ row.status === 'PUBLISHED' ? formatScore(row.effectivePoint) : '—' }}
          </template>
        </el-table-column>
        <el-table-column label="状态" min-width="180">
          <template #default="{ row }">
            <el-tag :type="gradeStatusTag(row.status)" size="small">
              {{ gradeStatusLabel(row.status) }}
            </el-tag>
            <el-tag v-if="row.isMakeupPassed === 1" type="success" size="small" class="row-tag">补考通过</el-tag>
            <el-tag
              v-else-if="row.makeupScore != null"
              type="danger"
              size="small"
              class="row-tag"
            >补考未过</el-tag>
            <el-alert
              v-if="row.status === 'DRAFT' && row.rejectReason"
              :title="'驳回原因：' + row.rejectReason"
              type="error"
              :closable="false"
              class="reject-alert"
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'DRAFT'">
              <el-button type="primary" link :loading="row.acting" :disabled="writeInProgress() || loading" @click="saveRow(row)">保存草稿</el-button>
              <el-button type="success" link :loading="row.acting" :disabled="writeInProgress() || loading" @click="submitRow(row)">提交</el-button>
            </template>
            <el-button v-else-if="canMakeup(row)" type="warning" link :disabled="writeInProgress() || loading" @click="openMakeup(row)">
              {{ row.makeupScore == null ? '补考' : '修改补考' }}
            </el-button>
            <span v-else-if="row.status === 'SUBMITTED'" class="muted">待教务审核</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="该教学班暂无成绩记录（学生选课后自动生成草稿）" :image-size="80" />
        </template>
      </el-table>

      <el-dialog
        v-model="makeupVisible"
        title="录入补考成绩"
        width="440px"
        :close-on-click-modal="false"
        :close-on-press-escape="!makeupSubmitting"
        :show-close="!makeupSubmitting"
      >
        <template v-if="makeupRow">
          <el-descriptions :column="1" border size="small" class="makeup-info">
            <el-descriptions-item label="学生">{{ makeupRow.studentNo }} {{ makeupRow.studentName }}</el-descriptions-item>
            <el-descriptions-item label="课程">{{ makeupRow.courseName }}</el-descriptions-item>
            <el-descriptions-item label="当前总评">{{ formatScore(makeupRow.totalScore) }}（不及格，具备补考资格）</el-descriptions-item>
          </el-descriptions>
          <el-form label-width="90px" class="makeup-form">
            <el-form-item label="补考成绩" required>
              <el-input-number
                v-model="makeupScore"
                :min="0"
                :max="100"
                :step="0.5"
                :precision="1"
                :disabled="makeupSubmitting"
                placeholder="0-100"
                controls-position="right"
                class="score-input"
              />
            </el-form-item>
          </el-form>
          <el-alert
            title="补考成绩≥60 视为补考通过：有效总分按 60 计、绩点 1.00；原始总分保持不变。"
            type="info"
            :closable="false"
            show-icon
          />
        </template>
        <template #footer>
          <el-button :disabled="makeupSubmitting" @click="makeupVisible = false">取消</el-button>
          <el-button type="primary" :loading="makeupSubmitting" @click="confirmMakeup">确定</el-button>
        </template>
      </el-dialog>
    </template>

    <el-empty v-else description="请从「我的教学班」选择要录入的教学班" :image-size="100">
      <el-button type="primary" @click="backToClasses">前往我的教学班</el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.entry-header {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.entry-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.course-name {
  font-size: 16px;
  font-weight: 600;
}

.class-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.header-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
}

.row-count {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}

.dirty-alert {
  margin-bottom: 12px;
}

.weight-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.weight-label {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.weight-tip {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.score-input {
  width: 120px;
}

.row-tag {
  margin-left: 6px;
}

.reject-alert {
  margin-top: 6px;
  padding: 4px 8px;
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.makeup-info {
  margin-bottom: 12px;
}

.makeup-form {
  margin-bottom: 12px;
}
</style>
