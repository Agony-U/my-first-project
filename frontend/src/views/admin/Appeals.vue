<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { page as appealPage, adminHandle } from '@/api/appeal'
import type { AppealView } from '@/types/appeal'
import { APPEAL_STATUS_LABELS, APPEAL_STATUS_TAG_TYPES } from '@/types/appeal'
import type { AppealStatus } from '@/types/appeal'
import { list as courseList } from '@/api/course'
import type { Course } from '@/api/course'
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

// 认可并改分对话框：三分数 + 答复必填；后端先改分留痕再置 ACCEPTED
const acceptVisible = ref(false)
const acceptTarget = ref<AppealView | null>(null)
const acceptCourse = ref<Course | null>(null)
const acceptForm = ref<{
  usualScore: number | null
  experimentScore: number | null
  finalScore: number | null
  reply: string
}>({ usualScore: null, experimentScore: null, finalScore: null, reply: '' })
const accepting = ref(false)

async function openAccept(row: AppealView) {
  acceptTarget.value = row
  acceptForm.value = { usualScore: null, experimentScore: null, finalScore: null, reply: '' }
  acceptCourse.value = null
  acceptVisible.value = true
  // AppealView 无 courseId：按课程名匹配课程取权重（匹配不到则三项均可填，由后端校验）
  try {
    const data = await courseList({ page: 1, size: 100 })
    acceptCourse.value = data.records.find((c) => c.name === row.courseName) ?? null
  } catch {
    // 拦截器已提示
  }
}

function acceptUsualDisabled(): boolean {
  return acceptCourse.value?.usualWeight === 0
}
function acceptExperimentDisabled(): boolean {
  return acceptCourse.value?.experimentWeight === 0
}
function acceptFinalDisabled(): boolean {
  return acceptCourse.value?.finalWeight === 0
}

async function confirmAccept() {
  const row = acceptTarget.value
  if (!row) return
  const reply = acceptForm.value.reply.trim()
  if (!reply) {
    ElMessage.warning('请填写处理答复')
    return
  }
  const c = acceptCourse.value
  if (c) {
    const missing: string[] = []
    if (c.usualWeight > 0 && acceptForm.value.usualScore == null) missing.push('平时')
    if (c.experimentWeight > 0 && acceptForm.value.experimentScore == null) missing.push('实验')
    if (c.finalWeight > 0 && acceptForm.value.finalScore == null) missing.push('期末')
    if (missing.length > 0) {
      ElMessage.warning(`${missing.join('、')}成绩不能为空（权重>0 必录）`)
      return
    }
  }
  accepting.value = true
  try {
    await adminHandle(row.id, {
      accept: true,
      reply,
      usualScore: acceptUsualDisabled() ? null : acceptForm.value.usualScore,
      experimentScore: acceptExperimentDisabled() ? null : acceptForm.value.experimentScore,
      finalScore: acceptFinalDisabled() ? null : acceptForm.value.finalScore,
    })
    acceptVisible.value = false
    ElMessage.success('已认可异议：成绩已按新分数修改并留痕')
    void load()
  } catch {
    // 拦截器已提示
  } finally {
    accepting.value = false
  }
}

// 驳回对话框：答复必填
const rejectVisible = ref(false)
const rejectTarget = ref<AppealView | null>(null)
const rejectReply = ref('')
const rejecting = ref(false)

function openReject(row: AppealView) {
  rejectTarget.value = row
  rejectReply.value = ''
  rejectVisible.value = true
}

async function confirmReject() {
  const row = rejectTarget.value
  if (!row) return
  const reply = rejectReply.value.trim()
  if (!reply) {
    ElMessage.warning('请填写处理答复')
    return
  }
  rejecting.value = true
  try {
    await adminHandle(row.id, { accept: false, reply })
    rejectVisible.value = false
    ElMessage.success('已驳回该异议')
    void load()
  } catch {
    // 拦截器已提示
  } finally {
    rejecting.value = false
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
      <span class="toolbar-tip">认可异议将先按新分数改分留痕，再置为已认可；驳回须填写答复</span>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
      <el-table-column label="学生" width="160">
        <template #default="{ row }">{{ row.studentNo }} {{ row.studentName }}</template>
      </el-table-column>
      <el-table-column prop="courseName" label="课程" min-width="140" show-overflow-tooltip />
      <el-table-column label="总分" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.totalScore) }}</template>
      </el-table-column>
      <el-table-column prop="reason" label="异议理由" min-width="170" show-overflow-tooltip />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="appealStatusTag(row.status)" size="small">{{ appealStatusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="教师意见" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.teacherOpinion ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="教务答复" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.reply ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="提出时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 'PENDING'">
            <el-button type="success" link @click="openAccept(row)">认可并改分</el-button>
            <el-button type="danger" link @click="openReject(row)">驳回</el-button>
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

    <el-dialog v-model="acceptVisible" title="认可异议并改分" width="520px" :close-on-click-modal="false">
      <template v-if="acceptTarget">
        <el-descriptions :column="1" border size="small" class="dialog-info">
          <el-descriptions-item label="学生">{{ acceptTarget.studentNo }} {{ acceptTarget.studentName }}</el-descriptions-item>
          <el-descriptions-item label="课程">{{ acceptTarget.courseName }}（当前总分 {{ formatScore(acceptTarget.totalScore) }}）</el-descriptions-item>
          <el-descriptions-item label="异议理由">{{ acceptTarget.reason }}</el-descriptions-item>
          <el-descriptions-item label="教师意见">{{ acceptTarget.teacherOpinion ?? '—' }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          title="认可后将先按新分数修改成绩并逐字段留痕（理由=处理答复），再将异议置为已认可。"
          type="warning"
          :closable="false"
          show-icon
          class="dialog-alert"
        />
        <el-form label-width="90px">
          <el-form-item label="平时成绩">
            <el-input-number
              v-model="acceptForm.usualScore"
              :min="0"
              :max="100"
              :step="0.5"
              :precision="1"
              :disabled="acceptUsualDisabled()"
              :placeholder="acceptUsualDisabled() ? '免填' : '0-100'"
              controls-position="right"
              class="score-input"
            />
          </el-form-item>
          <el-form-item label="实验成绩">
            <el-input-number
              v-model="acceptForm.experimentScore"
              :min="0"
              :max="100"
              :step="0.5"
              :precision="1"
              :disabled="acceptExperimentDisabled()"
              :placeholder="acceptExperimentDisabled() ? '免填' : '0-100'"
              controls-position="right"
              class="score-input"
            />
          </el-form-item>
          <el-form-item label="期末成绩">
            <el-input-number
              v-model="acceptForm.finalScore"
              :min="0"
              :max="100"
              :step="0.5"
              :precision="1"
              :disabled="acceptFinalDisabled()"
              :placeholder="acceptFinalDisabled() ? '免填' : '0-100'"
              controls-position="right"
              class="score-input"
            />
          </el-form-item>
          <el-form-item label="处理答复" required>
            <el-input
              v-model="acceptForm.reply"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-word-limit
              placeholder="请填写处理答复（必填，≤255 字，将作为改分理由留痕并答复学生）"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button @click="acceptVisible = false">取消</el-button>
        <el-button type="primary" :loading="accepting" @click="confirmAccept">认可并改分</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rejectVisible" title="驳回异议" width="480px" :close-on-click-modal="false">
      <template v-if="rejectTarget">
        <el-descriptions :column="1" border size="small" class="dialog-info">
          <el-descriptions-item label="学生">{{ rejectTarget.studentNo }} {{ rejectTarget.studentName }}</el-descriptions-item>
          <el-descriptions-item label="课程">{{ rejectTarget.courseName }}（总分 {{ formatScore(rejectTarget.totalScore) }}）</el-descriptions-item>
          <el-descriptions-item label="异议理由">{{ rejectTarget.reason }}</el-descriptions-item>
        </el-descriptions>
        <el-form label-width="90px">
          <el-form-item label="处理答复" required>
            <el-input
              v-model="rejectReply"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="请填写处理答复（必填，学生可见）"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="rejecting" @click="confirmReject">确定驳回</el-button>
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

.score-input {
  width: 160px;
}

@media (max-width: 576px) {
  .pagination-bar {
    justify-content: center;
  }
}
</style>
