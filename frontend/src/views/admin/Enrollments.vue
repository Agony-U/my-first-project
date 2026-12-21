<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ENROLLMENT_STATUS_LABELS, listByClass } from '@/api/enrollment'
import type { EnrollmentView } from '@/api/enrollment'
import { list as listTeachingClasses } from '@/api/teachingClass'
import type { TeachingClassView } from '@/api/teachingClass'

// 教学班下拉（后端 size 上限 100，全量拉取）
const teachingClasses = ref<TeachingClassView[]>([])
const selectedClassId = ref<number | null>(null)
const rows = ref<EnrollmentView[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)

onMounted(async () => {
  try {
    const data = await listTeachingClasses({ page: 1, size: 100 })
    teachingClasses.value = data.records
  } catch {
    // 拦截器已提示
  }
})

async function load() {
  // el-select 清空后值为 null/undefined：未选教学班不查名单
  if (!selectedClassId.value) {
    rows.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const data = await listByClass({
      page: page.value,
      size: size.value,
      teachingClassId: selectedClassId.value,
    })
    rows.value = data.records
    total.value = data.total
  } catch {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

function onClassChange() {
  page.value = 1
  void load()
}

function onSizeChange() {
  page.value = 1
  void load()
}

function classLabel(tc: TeachingClassView): string {
  return `${tc.courseName}（${tc.courseCode}）· ${tc.teacherName} · ${tc.semesterName}`
}

function statusLabel(row: EnrollmentView): string {
  return ENROLLMENT_STATUS_LABELS[row.status] ?? row.status
}

// LocalDateTime 序列化形如 2026-12-21T20:00:00 → 2026-12-21 20:00:00
function formatSelectedAt(value: string): string {
  return value ? value.replace('T', ' ').slice(0, 19) : ''
}

const emptyText = computed(() =>
  selectedClassId.value ? '该教学班暂无选课记录' : '请先选择教学班查看选课名单',
)
</script>

<template>
  <div class="enrollments-page">
    <div class="toolbar">
      <el-select
        v-model="selectedClassId"
        placeholder="请选择教学班"
        filterable
        clearable
        class="class-select"
        @change="onClassChange"
      >
        <el-option
          v-for="tc in teachingClasses"
          :key="tc.id"
          :label="classLabel(tc)"
          :value="tc.id"
        />
      </el-select>
      <span class="toolbar-tip">只读名单：按教学班查看学生选课结果</span>
    </div>

    <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
      <el-table-column prop="studentNo" label="学号" width="130" />
      <el-table-column prop="studentName" label="姓名" width="110" show-overflow-tooltip />
      <el-table-column prop="courseName" label="课程" min-width="150" show-overflow-tooltip />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">{{ statusLabel(row) }}</template>
      </el-table-column>
      <el-table-column label="是否重修" width="95">
        <template #default="{ row }">
          <el-tag v-if="row.isRetake === 1" type="warning" size="small">重修</el-tag>
          <span v-else>否</span>
        </template>
      </el-table-column>
      <el-table-column label="选课时间" min-width="165">
        <template #default="{ row }">{{ formatSelectedAt(row.selectedAt) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty :description="emptyText" :image-size="80" />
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

.class-select {
  width: 420px;
  max-width: 100%;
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