<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { page as appealPage } from '@/api/appeal'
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
</script>

<template>
  <div class="appeals-page">
    <div class="toolbar">
      <el-select v-model="statusFilter" placeholder="全部状态" clearable class="status-select" @change="onFilterChange">
        <el-option v-for="o in STATUS_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">我提交的成绩异议及处理进展（只读）；在「我的成绩」页可对已发布成绩提出异议</span>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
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
      <el-table-column label="教师意见" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.teacherOpinion ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="教务答复" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.reply ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="提出时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="处理时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.handledAt) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无异议记录" :image-size="80" />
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

@media (max-width: 576px) {
  .pagination-bar {
    justify-content: center;
  }
}
</style>
