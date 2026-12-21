<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { my as myClassesApi, formatClassTime } from '@/api/teachingClass'
import type { TeachingClassView } from '@/api/teachingClass'
import { list as semesterList } from '@/api/semester'
import type { Semester } from '@/api/semester'
import { formatWeeks } from '@/utils/format'

const router = useRouter()

const classes = ref<TeachingClassView[]>([])
const semesters = ref<Semester[]>([])
const semesterId = ref<number | null>(null)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    // 核心表格与参考数据独立加载：学期端点失败不清空教学班表（去掉全有全无放大器）
    const [listRes, semRes] = await Promise.allSettled([myClassesApi(), semesterList({ page: 1, size: 100 })])
    if (listRes.status === 'fulfilled') classes.value = listRes.value
    if (semRes.status === 'fulfilled') semesters.value = semRes.value.records
    // 任一失败拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(load)

// 学期筛选为客户端过滤（/teaching-classes/my 不分页、无学期参数）
const filtered = computed(() =>
  semesterId.value == null ? classes.value : classes.value.filter((c) => c.semesterId === semesterId.value),
)

// 学期选项：/semesters 列表 + 教学班冗余字段派生（参考端点失败时筛选仍可用）
const semesterOptions = computed(() => {
  const map = new Map<number, string>()
  for (const s of semesters.value) map.set(s.id, s.name)
  for (const c of classes.value) {
    if (c.semesterId != null && !map.has(c.semesterId)) map.set(c.semesterId, c.semesterName ?? `学期${c.semesterId}`)
  }
  return [...map.entries()].map(([id, name]) => ({ id, name }))
})

function statusTagType(status: string): 'primary' | 'warning' | 'info' {
  if (status === '选课中') return 'primary'
  if (status === '进行中') return 'warning'
  return 'info'
}

function enterGradeEntry(row: TeachingClassView) {
  void router.push({ path: '/teacher/grade-entry', query: { teachingClassId: String(row.id) } })
}
</script>

<template>
  <div class="my-classes-page">
    <div class="toolbar">
      <el-select
        v-model="semesterId"
        placeholder="全部学期"
        clearable
        class="semester-select"
      >
        <el-option v-for="s in semesterOptions" :key="s.id" :label="s.name" :value="s.id" />
      </el-select>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <span class="toolbar-tip">点击「录入成绩」进入该教学班的成绩录入页</span>
    </div>

    <el-table v-loading="loading" :data="filtered" row-key="id" border stripe>
      <el-table-column prop="courseCode" label="课程代码" width="110" />
      <el-table-column prop="courseName" label="课程名称" min-width="150" show-overflow-tooltip />
      <el-table-column prop="semesterName" label="学期" min-width="170" show-overflow-tooltip />
      <el-table-column prop="capacity" label="容量" width="70" align="center" />
      <el-table-column prop="selectedCount" label="已选人数" width="90" align="center" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" size="small">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="上课时间" min-width="200">
        <template #default="{ row }">
          {{ formatClassTime(row.dayOfWeek, row.startSection, row.endSection) }}
          {{ formatWeeks(row.weeks) }}
        </template>
      </el-table-column>
      <el-table-column prop="location" label="地点" min-width="110" show-overflow-tooltip />
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button type="primary" link @click="enterGradeEntry(row)">录入成绩</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无教学班" :image-size="80" />
      </template>
    </el-table>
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

.semester-select {
  width: 260px;
  max-width: 100%;
}

.toolbar-tip {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
