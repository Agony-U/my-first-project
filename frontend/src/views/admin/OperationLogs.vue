<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { page as logPage } from '@/api/operationLog'
import type { OperationLogView } from '@/types/operationLog'
import { OPERATION_LOG_MODULE_OPTIONS } from '@/types/operationLog'
import { formatDateTime } from '@/utils/format'

const rows = ref<OperationLogView[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const moduleFilter = ref<string | null>(null)
const loading = ref(false)
let reqSeq = 0

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    const data = await logPage({
      page: page.value,
      size: size.value,
      module: moduleFilter.value ?? undefined,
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
</script>

<template>
  <div class="operation-logs-page">
    <div class="toolbar">
      <el-select v-model="moduleFilter" placeholder="全部模块" clearable class="module-select" @change="onFilterChange">
        <el-option v-for="o in OPERATION_LOG_MODULE_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">只读审计日志：成绩审核/改分、异议处理等关键操作自动留痕</span>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
      <el-table-column label="操作人" width="130">
        <template #default="{ row }">{{ row.operatorName ?? '—' }}</template>
      </el-table-column>
      <el-table-column prop="module" label="模块" width="110" />
      <el-table-column prop="action" label="动作" width="160" show-overflow-tooltip />
      <el-table-column label="详情" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">{{ row.detail ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="IP" width="130">
        <template #default="{ row }">{{ row.ip ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="操作时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无操作日志" :image-size="80" />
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

.module-select {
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
