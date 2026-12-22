<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { page as appealPage, teacherHandle } from '@/api/appeal'
import type { AppealView } from '@/types/appeal'
import { APPEAL_STATUS_LABELS, APPEAL_STATUS_TAG_TYPES } from '@/types/appeal'
import type { AppealStatus } from '@/types/appeal'
import { formatDateTime, formatScore } from '@/utils/format'

const rows = ref<AppealView[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const statusFilter = ref<AppealStatus | null>(null)
const loading = ref(false)
let reqSeq = 0

const STATUS_OPTIONS: { label: string; value: AppealStatus }[] = [
  { label: '待处理', value: 'PENDING' },
  { label: '已认可', value: 'ACCEPTED' },
  { label: '已驳回', value: 'REJECTED' },
]

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    const data = await appealPage({
      page: page.value,
      size: size.value,
      status: statusFilter.value ?? undefined,
    })
    if (seq !== reqSeq) return
    rows.value = data.records
    total.value = data.total
  } catch {
    // 拦截器已提示
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

function onFilterChange() {
  page.value = 1
  void load()
}

function onSizeChange() {
  page.value = 1
  void load()
}

// slot row 为 any：经类型化助手索引状态映射，避免隐式 any 索引
function appealStatusLabel(s: AppealStatus): string {
  return APPEAL_STATUS_LABELS[s]
}
function appealStatusTag(s: AppealStatus): 'warning' | 'success' | 'danger' {
  return APPEAL_STATUS_TAG_TYPES[s]
}

// 教师已认可转教务后 status 仍为 PENDING，但不能再点驳回/再次转交；后端亦已拒绝二次处理
function isForwarded(row: AppealView): boolean {
  return row.teacherOpinion != null && row.teacherOpinion.trim().length > 0
}

// 处理对话框：reject=驳回（REJECTED）/ forward=认可转教务（仍 PENDING，教师不改分）
const dialogVisible = ref(false)
const dialogMode = ref<'reject' | 'forward'>('reject')
const target = ref<AppealView | null>(null)
const text = ref('')
const submitting = ref(false)

function openDialog(row: AppealView, mode: 'reject' | 'forward') {
  if (submitting.value) return
  if (row.status !== 'PENDING') {
    ElMessage.warning('该异议已处理，请刷新列表')
    return
  }
  if (isForwarded(row)) {
    ElMessage.warning('该异议已认可并转教务，请等待教务处理，不能重复处理')
    return
  }
  target.value = row
  dialogMode.value = mode
  text.value = ''
  dialogVisible.value = true
}

async function confirmHandle() {
  const row = target.value
  if (!row || submitting.value) return
  if (row.status !== 'PENDING' || isForwarded(row)) {
    ElMessage.warning('该异议已处理或已转教务，请刷新列表')
    dialogVisible.value = false
    void load()
    return
  }
  const trimmed = text.value.trim()
  if (!trimmed) {
    ElMessage.warning(dialogMode.value === 'reject' ? '请填写驳回理由' : '请填写教师意见')
    return
  }
  submitting.value = true
  try {
    await teacherHandle(row.id, { reject: dialogMode.value === 'reject', text: trimmed })
    if (target.value?.id === row.id) dialogVisible.value = false
    ElMessage.success(dialogMode.value === 'reject' ? '已驳回该异议' : '已认可并转教务处理（异议仍为待处理）')
    void load()
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="appeals-page">
    <div class="toolbar">
      <el-select v-model="statusFilter" placeholder="全部状态" clearable class="status-select" @change="onFilterChange">
        <el-option v-for="o in STATUS_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">仅可处理本人教学班学生的异议；认可后转教务改分，教师无权修改成绩；已转教务的异议不可重复处理</span>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
      <el-table-column label="学生" width="160">
        <template #default="{ row }">{{ row.studentNo }} {{ row.studentName }}</template>
      </el-table-column>
      <el-table-column prop="courseName" label="课程" min-width="140" show-overflow-tooltip />
      <el-table-column label="总分" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.totalScore) }}</template>
      </el-table-column>
      <el-table-column prop="reason" label="异议理由" min-width="180" show-overflow-tooltip />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="appealStatusTag(row.status)" size="small">{{ appealStatusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="teacherOpinion" label="教师意见" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.teacherOpinion ?? '—' }}</template>
      </el-table-column>
      <el-table-column prop="reply" label="答复" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.reply ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="提出时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 'PENDING'">
            <el-tag v-if="isForwarded(row)" type="info" size="small" effect="plain">已转教务 · 待处理</el-tag>
            <template v-else>
              <el-button type="danger" link :disabled="submitting" @click="openDialog(row, 'reject')">驳回</el-button>
              <el-button type="primary" link :disabled="submitting" @click="openDialog(row, 'forward')">认可转教务</el-button>
            </template>
          </template>
          <span v-else class="muted">已处理</span>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无成绩异议" :image-size="80" />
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

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'reject' ? '驳回异议' : '认可并转教务'"
      width="480px"
      :close-on-click-modal="false"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
    >
      <template v-if="target">
        <el-descriptions :column="1" border size="small" class="dialog-info">
          <el-descriptions-item label="学生">{{ target.studentNo }} {{ target.studentName }}</el-descriptions-item>
          <el-descriptions-item label="课程">{{ target.courseName }}（总分 {{ formatScore(target.totalScore) }}）</el-descriptions-item>
          <el-descriptions-item label="异议理由">{{ target.reason }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-if="dialogMode === 'forward'"
          title="认可后异议转教务处理（状态仍为待处理），由教务决定是否改分；教师无权修改成绩。"
          type="info"
          :closable="false"
          show-icon
          class="dialog-alert"
        />
        <el-form label-width="90px" :disabled="submitting">
          <el-form-item :label="dialogMode === 'reject' ? '驳回理由' : '教师意见'" required>
            <el-input
              v-model="text"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              :placeholder="dialogMode === 'reject' ? '请填写驳回理由（必填）' : '请填写教师意见（必填），将随异议转交教务'"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button :disabled="submitting" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="confirmHandle">确定</el-button>
      </template>
    </el-dialog>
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

.status-select {
  width: 160px;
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

.muted {
  color: var(--el-text-color-secondary);
  font-size: 13px;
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
