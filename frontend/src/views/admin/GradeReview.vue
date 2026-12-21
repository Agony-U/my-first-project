<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { page as gradePage, review } from '@/api/grade'
import type { GradeStatus, GradeView } from '@/types/grade'
import { GRADE_STATUS_LABELS, GRADE_STATUS_TAG_TYPES } from '@/types/grade'
import { formatDateTime, formatScore } from '@/utils/format'
import GradeChange from '@/views/admin/GradeChange.vue'

// 顶部 tab：待审核（SUBMITTED）/ 已发布（PUBLISHED，可改分）
const status = ref<'SUBMITTED' | 'PUBLISHED'>('SUBMITTED')
const rows = ref<GradeView[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
let reqSeq = 0

const selected = ref<GradeView[]>([])
const batchApproving = ref(false)

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    const data = await gradePage({ page: page.value, size: size.value, status: status.value })
    if (seq !== reqSeq) return
    rows.value = data.records
    total.value = data.total
    selected.value = []
  } catch {
    // 拦截器已提示
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

function onTabChange() {
  page.value = 1
  void load()
}

function onSizeChange() {
  page.value = 1
  void load()
}

function onSelectionChange(selection: GradeView[]) {
  selected.value = selection
}

function studentLabel(row: GradeView): string {
  return `${row.studentNo ?? ''} ${row.studentName ?? ''}`.trim() || '—'
}

// slot row 为 any：经类型化助手索引状态映射
function gradeStatusLabel(s: GradeStatus): string {
  return GRADE_STATUS_LABELS[s]
}
function gradeStatusTag(s: GradeStatus): 'info' | 'warning' | 'success' {
  return GRADE_STATUS_TAG_TYPES[s]
}

// 单个通过
async function approveOne(row: GradeView) {
  try {
    await ElMessageBox.confirm(
      `确定通过「${studentLabel(row)}」的「${row.courseName}」成绩吗？通过后学生即可见。`,
      '审核通过',
      { type: 'warning', confirmButtonText: '通过', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await review(row.id, { approved: true })
    ElMessage.success('已通过，成绩已发布')
    void load()
  } catch {
    // 拦截器已提示
  }
}

// 驳回对话框：理由必填（后端「驳回必须填写理由」）
const rejectVisible = ref(false)
const rejectTarget = ref<GradeView | null>(null)
const rejectReason = ref('')
const rejecting = ref(false)

function openReject(row: GradeView) {
  rejectTarget.value = row
  rejectReason.value = ''
  rejectVisible.value = true
}

async function confirmReject() {
  const row = rejectTarget.value
  if (!row) return
  const reason = rejectReason.value.trim()
  if (!reason) {
    ElMessage.warning('请填写驳回理由')
    return
  }
  rejecting.value = true
  try {
    await review(row.id, { approved: false, rejectReason: reason })
    rejectVisible.value = false
    ElMessage.success('已驳回，成绩退回草稿并通知教师')
    void load()
  } catch {
    // 拦截器已提示
  } finally {
    rejecting.value = false
  }
}

// 批量通过：后端无批量端点，逐条 POST 后汇总成功/失败
async function batchApprove() {
  if (selected.value.length === 0) {
    ElMessage.warning('请先勾选要通过的成绩')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定批量通过选中的 ${selected.value.length} 条成绩吗？通过后学生即可见。`,
      '批量通过',
      { type: 'warning', confirmButtonText: '通过', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  batchApproving.value = true
  let ok = 0
  let fail = 0
  for (const row of selected.value) {
    try {
      await review(row.id, { approved: true })
      ok++
    } catch {
      fail++
    }
  }
  batchApproving.value = false
  ElMessage.success(`批量通过完成：成功 ${ok} 条${fail > 0 ? `，失败 ${fail} 条` : ''}`)
  void load()
}

// 改分对话框（仅 PUBLISHED）
const changeVisible = ref(false)
const changeTarget = ref<GradeView | null>(null)

function openChange(row: GradeView) {
  changeTarget.value = row
  changeVisible.value = true
}

const timeLabel = computed(() => (status.value === 'SUBMITTED' ? '提交时间' : '发布时间'))
</script>

<template>
  <div class="grade-review-page">
    <div class="toolbar">
      <el-radio-group v-model="status" @change="onTabChange">
        <el-radio-button value="SUBMITTED">待审核</el-radio-button>
        <el-radio-button value="PUBLISHED">已发布</el-radio-button>
      </el-radio-group>
      <el-button
        v-if="status === 'SUBMITTED'"
        type="primary"
        :disabled="selected.length === 0"
        :loading="batchApproving"
        @click="batchApprove"
      >批量通过{{ selected.length > 0 ? `（${selected.length}）` : '' }}</el-button>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">
        {{ status === 'SUBMITTED' ? '审核教师提交的成绩：通过后发布给学生，驳回退回草稿' : '已发布成绩仅教务可改分，改分逐字段留痕' }}
      </span>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      row-key="id"
      border
      stripe
      @selection-change="onSelectionChange"
    >
      <el-table-column v-if="status === 'SUBMITTED'" type="selection" width="45" />
      <el-table-column label="学生" width="160">
        <template #default="{ row }">{{ studentLabel(row) }}</template>
      </el-table-column>
      <el-table-column prop="courseName" label="课程" min-width="140" show-overflow-tooltip />
      <el-table-column label="平时" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.usualScore) }}</template>
      </el-table-column>
      <el-table-column label="实验" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.experimentScore) }}</template>
      </el-table-column>
      <el-table-column label="期末" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.finalScore) }}</template>
      </el-table-column>
      <el-table-column label="总分" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.totalScore) }}</template>
      </el-table-column>
      <el-table-column label="绩点" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.gradePoint) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="gradeStatusTag(row.status)" size="small">{{ gradeStatusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="timeLabel" width="165">
        <template #default="{ row }">
          {{ formatDateTime(status === 'SUBMITTED' ? row.submittedAt : row.publishedAt) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <template v-if="status === 'SUBMITTED'">
            <el-button type="success" link @click="approveOne(row)">通过</el-button>
            <el-button type="danger" link @click="openReject(row)">驳回</el-button>
          </template>
          <el-button v-else type="primary" link @click="openChange(row)">改分</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :description="status === 'SUBMITTED' ? '暂无待审核成绩' : '暂无已发布成绩'" :image-size="80" />
      </template>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next, jumper"
        background
        @current-change="load"
        @size-change="onSizeChange"
      />
    </div>

    <el-dialog v-model="rejectVisible" title="驳回成绩" width="480px" :close-on-click-modal="false">
      <template v-if="rejectTarget">
        <el-descriptions :column="1" border size="small" class="dialog-info">
          <el-descriptions-item label="学生">{{ studentLabel(rejectTarget) }}</el-descriptions-item>
          <el-descriptions-item label="课程">{{ rejectTarget.courseName }}（总分 {{ formatScore(rejectTarget.totalScore) }}）</el-descriptions-item>
        </el-descriptions>
        <el-alert title="驳回后成绩退回草稿状态，教师可修改后重新提交。" type="info" :closable="false" show-icon class="dialog-alert" />
        <el-form label-width="90px">
          <el-form-item label="驳回理由" required>
            <el-input
              v-model="rejectReason"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-word-limit
              placeholder="请填写驳回理由（必填，教师可见）"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="rejecting" @click="confirmReject">确定驳回</el-button>
      </template>
    </el-dialog>

    <GradeChange v-if="changeTarget" v-model="changeVisible" :grade="changeTarget" @saved="load" />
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

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
  overflow-x: auto;
}

.dialog-info {
  margin-bottom: 12px;
}

.dialog-alert {
  margin-bottom: 12px;
}

@media (max-width: 576px) {
  .pagination-bar {
    justify-content: center;
  }
}
</style>
