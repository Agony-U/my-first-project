<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { available, formatClassTime } from '@/api/teachingClass'
import type { AvailableClassView } from '@/api/teachingClass'
import { enroll, my, withdraw } from '@/api/enrollment'
import type { EnrollmentView } from '@/api/enrollment'
import { COURSE_CATEGORY_LABELS } from '@/api/course'
import { formatWeeks } from '@/utils/format'

const classes = ref<AvailableClassView[]>([])
const myEnrollments = ref<EnrollmentView[]>([])
const loading = ref(false)
const keyword = ref('')
// 正在提交选课/退选的教学班 id：防止重复点击
const actingId = ref<number | null>(null)

// 同时刷新可选列表与我的选课（退选需要 my 里的记录 id）
async function loadAll() {
  loading.value = true
  try {
    // final-fix F6：可选列表与我的选课独立加载，任一端点失败不清空另一端数据
    const [availableRes, mineRes] = await Promise.allSettled([available(), my()])
    if (availableRes.status === 'fulfilled') classes.value = availableRes.value
    if (mineRes.status === 'fulfilled') myEnrollments.value = mineRes.value
    // 任一失败拦截器已提示（错误提示已由 http 拦截器统一弹出）
  } finally {
    loading.value = false
  }
}
onMounted(loadAll)

// 课程名/代码本地搜索（available 为当前学期全量列表）
const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) {
    return classes.value
  }
  return classes.value.filter(
    (c) => c.courseName.toLowerCase().includes(kw) || c.courseCode.toLowerCase().includes(kw),
  )
})

function categoryLabel(row: AvailableClassView): string {
  return COURSE_CATEGORY_LABELS[row.category] ?? row.category
}

function timeLabel(row: AvailableClassView): string {
  return formatClassTime(row.dayOfWeek, row.startSection, row.endSection)
}

// 禁选条件以后端标记为准：满员 / 时间冲突 / 限本院
function selectDisabled(row: AvailableClassView): boolean {
  return row.full || row.conflict || !row.eligible
}

async function doEnroll(row: AvailableClassView) {
  actingId.value = row.id
  try {
    await enroll({ teachingClassId: row.id })
    ElMessage.success('选课成功')
    await loadAll()
  } catch {
    // 业务错误（容量已满/上课时间冲突/不在选课时间窗口内等）已由拦截器透传后端中文提示
  } finally {
    actingId.value = null
  }
}

async function doWithdraw(row: AvailableClassView) {
  // available 不含 enrollmentId：从我的选课里按 teachingClassId 匹配 SELECTED 记录取 id
  const record = myEnrollments.value.find(
    (e) => e.teachingClassId === row.id && e.status === 'SELECTED',
  )
  if (!record) {
    ElMessage.error('未找到选课记录，请刷新后重试')
    await loadAll()
    return
  }
  actingId.value = row.id
  try {
    await withdraw(record.id)
    ElMessage.success('退选成功')
    await loadAll()
  } catch {
    // 拦截器已提示（如「成绩已提交，不可退选」）
  } finally {
    actingId.value = null
  }
}
</script>

<template>
  <div class="selection-center">
    <div class="toolbar">
      <div class="toolbar-search">
        <el-input
          v-model="keyword"
          placeholder="搜索课程名称/代码"
          clearable
          class="search-input"
          :prefix-icon="Search"
        />
        <el-button :icon="Refresh" @click="loadAll">刷新</el-button>
      </div>
      <span class="toolbar-tip">共 {{ filtered.length }} 个教学班（当前学期）</span>
    </div>

    <el-table v-loading="loading" :data="filtered" row-key="id" border stripe>
      <el-table-column prop="courseCode" label="课程代码" width="110" show-overflow-tooltip />
      <el-table-column prop="courseName" label="课程名称" min-width="150" show-overflow-tooltip />
      <el-table-column label="课程类别" width="100">
        <template #default="{ row }">{{ categoryLabel(row) }}</template>
      </el-table-column>
      <el-table-column prop="credit" label="学分" width="70" />
      <el-table-column prop="teacherName" label="教师" width="90" show-overflow-tooltip />
      <el-table-column label="上课时间" min-width="130">
        <template #default="{ row }">{{ timeLabel(row) }}</template>
      </el-table-column>
      <el-table-column label="周次" width="90" show-overflow-tooltip>
        <template #default="{ row }">{{ formatWeeks(row.weeks) }}</template>
      </el-table-column>
      <el-table-column prop="location" label="地点" min-width="110" show-overflow-tooltip />
      <el-table-column label="已选/容量" width="95">
        <template #default="{ row }">{{ row.selectedCount }}/{{ row.capacity }}</template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="85" />
      <el-table-column label="标记" min-width="150">
        <template #default="{ row }">
          <el-tag v-if="row.enrolled" type="success" size="small" class="mark-tag">已选</el-tag>
          <el-tag v-if="row.full" type="info" size="small" class="mark-tag">已满</el-tag>
          <el-tag v-if="row.conflict" type="warning" size="small" class="mark-tag">时间冲突</el-tag>
          <el-tag v-if="!row.eligible" type="danger" size="small" class="mark-tag">限本院</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.enrolled"
            link
            type="danger"
            :loading="actingId === row.id"
            @click="doWithdraw(row)"
          >退选</el-button>
          <el-button
            v-else
            link
            type="primary"
            :disabled="selectDisabled(row)"
            :loading="actingId === row.id"
            @click="doEnroll(row)"
          >选课</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="当前学期暂无可选教学班" :image-size="80" />
      </template>
    </el-table>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.toolbar-search {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.search-input {
  width: 240px;
  max-width: 100%;
}

.toolbar-tip {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.mark-tag {
  margin-right: 4px;
}
</style>
