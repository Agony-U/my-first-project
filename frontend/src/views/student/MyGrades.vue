<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { my as myGradesApi } from '@/api/grade'
import type { GradeView, MyGradesView } from '@/types/grade'
import { page as appealPage, create as createAppeal } from '@/api/appeal'
import type { AppealView } from '@/types/appeal'
import { APPEAL_STATUS_LABELS, APPEAL_STATUS_TAG_TYPES } from '@/types/appeal'
import { formatScore } from '@/utils/format'

const router = useRouter()

const view = ref<MyGradesView | null>(null)
const appealByGrade = ref<Map<number, AppealView>>(new Map())
const loading = ref(false)
let reqSeq = 0

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    // final-fix F6：核心成绩与参考数据（异议记录）独立加载，参考端点失败不清空成绩表
    const [gradeRes, appealRes] = await Promise.allSettled([myGradesApi(), appealPage({ page: 1, size: 100 })])
    if (seq !== reqSeq) return
    if (gradeRes.status === 'fulfilled') view.value = gradeRes.value
    if (appealRes.status === 'fulfilled') {
      const map = new Map<number, AppealView>()
      for (const a of appealRes.value.records) map.set(a.gradeId, a)
      appealByGrade.value = map
    }
    // 任一失败拦截器已提示；异议记录未取到时按成绩状态安全降级
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

onMounted(load)

const grades = computed<GradeView[]>(() => view.value?.grades ?? [])

// 已获学分：同一课程（重修）只计一次，取有效总分最高的一条；>=60 累加该课学分
const earnedCredits = computed(() => {
  const best = new Map<string, GradeView>()
  for (const g of grades.value) {
    const key = g.courseId != null ? `c${g.courseId}` : `g${g.id}`
    const prev = best.get(key)
    if (!prev || (g.effectiveTotal ?? -1) > (prev.effectiveTotal ?? -1)) best.set(key, g)
  }
  let sum = 0
  for (const g of best.values()) {
    if (g.effectiveTotal != null && g.effectiveTotal >= 60 && g.credit != null) sum += g.credit
  }
  return Math.round(sum * 10) / 10
})

const gpaText = computed(() => (view.value ? view.value.gpa.toFixed(2) : '—'))
const classRankText = computed(() => (view.value?.classRank != null ? String(view.value.classRank) : '暂无排名'))
const majorRankText = computed(() => (view.value?.majorRank != null ? String(view.value.majorRank) : '暂无排名'))

// 提异议对话框：仅本人已发布成绩，每条成绩限一条（后端约束，前端按已有异议隐藏按钮）
const appealVisible = ref(false)
const appealTarget = ref<GradeView | null>(null)
const appealReason = ref('')
const appealing = ref(false)

function openAppeal(row: GradeView) {
  appealTarget.value = row
  appealReason.value = ''
  appealVisible.value = true
}

async function confirmAppeal() {
  const row = appealTarget.value
  if (!row) return
  const reason = appealReason.value.trim()
  if (!reason) {
    ElMessage.warning('请填写异议理由')
    return
  }
  appealing.value = true
  try {
    await createAppeal({ gradeId: row.id, reason })
    appealVisible.value = false
    ElMessage.success('异议已提交，等待教师处理')
    void load()
  } catch {
    // 拦截器已提示（如「已提交过异议」）
  } finally {
    appealing.value = false
  }
}

function goAppeals() {
  void router.push('/student/appeals')
}
</script>

<template>
  <div class="my-grades-page" v-loading="loading">
    <el-row :gutter="12" class="stat-cards">
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">平均绩点（GPA）</div>
          <div class="stat-value gpa">{{ gpaText }}</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">已获学分</div>
          <div class="stat-value">{{ earnedCredits }}</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">班级排名</div>
          <div class="stat-value rank">{{ classRankText }}</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">专业排名</div>
          <div class="stat-value rank">{{ majorRankText }}</div>
        </el-card>
      </el-col>
    </el-row>

    <div class="toolbar">
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      <el-button link type="primary" @click="goAppeals">我的异议记录</el-button>
      <span class="toolbar-tip">仅展示已发布成绩；补考通过后有效总分按 60 计、绩点 1.00；重修课程 GPA 取最高一次</span>
    </div>

    <el-table :data="grades" row-key="id" border stripe>
      <el-table-column label="课程" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.courseName }}
          <span class="course-code">（{{ row.courseCode }}）</span>
        </template>
      </el-table-column>
      <el-table-column label="学分" width="70" align="center">
        <template #default="{ row }">{{ formatScore(row.credit) }}</template>
      </el-table-column>
      <el-table-column label="平时" width="75" align="center">
        <template #default="{ row }">{{ formatScore(row.usualScore) }}</template>
      </el-table-column>
      <el-table-column label="实验" width="75" align="center">
        <template #default="{ row }">{{ formatScore(row.experimentScore) }}</template>
      </el-table-column>
      <el-table-column label="期末" width="75" align="center">
        <template #default="{ row }">{{ formatScore(row.finalScore) }}</template>
      </el-table-column>
      <el-table-column label="总分" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.effectiveTotal) }}</template>
      </el-table-column>
      <el-table-column label="绩点" width="80" align="center">
        <template #default="{ row }">{{ formatScore(row.effectivePoint) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default>
          <el-tag type="success" size="small">已发布</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="补考" width="130" align="center">
        <template #default="{ row }">
          <template v-if="row.makeupScore != null">
            <el-tag :type="row.isMakeupPassed === 1 ? 'success' : 'danger'" size="small">
              {{ row.isMakeupPassed === 1 ? '补考通过' : '补考未过' }}
            </el-tag>
            <span class="makeup-score">{{ formatScore(row.makeupScore) }}</span>
          </template>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="重修" width="80" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.isRetake === 1" type="warning" size="small">重修</el-tag>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="异议" width="120" align="center" fixed="right">
        <template #default="{ row }">
          <el-tag
            v-if="appealByGrade.get(row.id)"
            :type="APPEAL_STATUS_TAG_TYPES[appealByGrade.get(row.id)!.status]"
            size="small"
          >{{ APPEAL_STATUS_LABELS[appealByGrade.get(row.id)!.status] }}</el-tag>
          <el-button v-else type="primary" link @click="openAppeal(row)">提异议</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无已发布成绩" :image-size="80" />
      </template>
    </el-table>

    <el-dialog v-model="appealVisible" title="提出成绩异议" width="480px" :close-on-click-modal="false">
      <template v-if="appealTarget">
        <el-descriptions :column="1" border size="small" class="dialog-info">
          <el-descriptions-item label="课程">{{ appealTarget.courseName }}（{{ appealTarget.courseCode }}）</el-descriptions-item>
          <el-descriptions-item label="当前总分">{{ formatScore(appealTarget.effectiveTotal) }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          title="每条成绩仅可提交一次异议；提交后先由任课教师处理，必要时转教务决定是否改分。"
          type="info"
          :closable="false"
          show-icon
          class="dialog-alert"
        />
        <el-form label-width="90px">
          <el-form-item label="异议理由" required>
            <el-input
              v-model="appealReason"
              type="textarea"
              :rows="4"
              maxlength="500"
              show-word-limit
              placeholder="请说明异议理由（必填），如分数核算疑问、漏录项等"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button @click="appealVisible = false">取消</el-button>
        <el-button type="primary" :loading="appealing" @click="confirmAppeal">提交异议</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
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

.stat-value.gpa {
  color: var(--el-color-primary);
}

.stat-value.rank {
  font-size: 20px;
}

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

.course-code {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.makeup-score {
  margin-left: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.muted {
  color: var(--el-text-color-secondary);
}

.dialog-info {
  margin-bottom: 12px;
}

.dialog-alert {
  margin-bottom: 12px;
}

</style>
