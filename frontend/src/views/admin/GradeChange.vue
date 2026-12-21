<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { change } from '@/api/grade'
import type { GradeView } from '@/types/grade'
import { list as courseList } from '@/api/course'
import type { Course } from '@/api/course'
import { formatScore } from '@/utils/format'

const props = defineProps<{ grade: GradeView }>()
const emit = defineEmits<{ saved: [] }>()
const visible = defineModel<boolean>({ default: false })

const course = ref<Course | null>(null)
const submitting = ref(false)
const form = ref<{
  usualScore: number | null
  experimentScore: number | null
  finalScore: number | null
  reason: string
}>({ usualScore: null, experimentScore: null, finalScore: null, reason: '' })

// 打开时回填当前分数并取课程权重（权重 0 项禁用免填）。
// immediate：GradeReview 以 v-if 挂载本组件时 visible 已为 true，无 immediate 首开不触发 watch → 不回填/不禁用/跳过必录校验
watch(visible, async (v) => {
  if (!v) return
  form.value = {
    usualScore: props.grade.usualScore,
    experimentScore: props.grade.experimentScore,
    finalScore: props.grade.finalScore,
    reason: '',
  }
  course.value = null
  try {
    const data = await courseList({ page: 1, size: 100 })
    course.value = data.records.find((c) => c.id === props.grade.courseId) ?? null
  } catch {
    // 拦截器已提示；权重未知时三项均可编辑，由后端校验完整性
  }
}, { immediate: true })

function usualDisabled(): boolean {
  return course.value?.usualWeight === 0
}
function experimentDisabled(): boolean {
  return course.value?.experimentWeight === 0
}
function finalDisabled(): boolean {
  return course.value?.finalWeight === 0
}

async function confirm() {
  const reason = form.value.reason.trim()
  if (!reason) {
    ElMessage.warning('请填写改分理由')
    return
  }
  const c = course.value
  if (c) {
    const missing: string[] = []
    if (c.usualWeight > 0 && form.value.usualScore == null) missing.push('平时')
    if (c.experimentWeight > 0 && form.value.experimentScore == null) missing.push('实验')
    if (c.finalWeight > 0 && form.value.finalScore == null) missing.push('期末')
    if (missing.length > 0) {
      ElMessage.warning(`${missing.join('、')}成绩不能为空（权重>0 必录）`)
      return
    }
  }
  submitting.value = true
  try {
    await change(props.grade.id, {
      usualScore: usualDisabled() ? null : form.value.usualScore,
      experimentScore: experimentDisabled() ? null : form.value.experimentScore,
      finalScore: finalDisabled() ? null : form.value.finalScore,
      reason,
    })
    visible.value = false
    ElMessage.success('改分成功，变更已留痕')
    emit('saved')
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" title="修改已发布成绩" width="520px" :close-on-click-modal="false">
    <el-descriptions :column="1" border size="small" class="change-info">
      <el-descriptions-item label="学生">{{ grade.studentNo }} {{ grade.studentName }}</el-descriptions-item>
      <el-descriptions-item label="课程">{{ grade.courseName }}（{{ grade.courseCode }}）</el-descriptions-item>
      <el-descriptions-item label="当前总分">{{ formatScore(grade.totalScore) }}</el-descriptions-item>
      <el-descriptions-item label="当前绩点">{{ formatScore(grade.gradePoint) }}</el-descriptions-item>
    </el-descriptions>

    <el-alert
      title="改分将逐字段记录变更留痕（旧值/新值/操作人/理由），请谨慎操作。"
      type="warning"
      :closable="false"
      show-icon
      class="change-alert"
    />

    <el-form label-width="90px">
      <el-form-item label="平时成绩">
        <el-input-number
          v-model="form.usualScore"
          :min="0"
          :max="100"
          :step="0.5"
          :precision="1"
          :disabled="usualDisabled()"
          :placeholder="usualDisabled() ? '免填' : '0-100'"
          controls-position="right"
          class="score-input"
        />
      </el-form-item>
      <el-form-item label="实验成绩">
        <el-input-number
          v-model="form.experimentScore"
          :min="0"
          :max="100"
          :step="0.5"
          :precision="1"
          :disabled="experimentDisabled()"
          :placeholder="experimentDisabled() ? '免填' : '0-100'"
          controls-position="right"
          class="score-input"
        />
      </el-form-item>
      <el-form-item label="期末成绩">
        <el-input-number
          v-model="form.finalScore"
          :min="0"
          :max="100"
          :step="0.5"
          :precision="1"
          :disabled="finalDisabled()"
          :placeholder="finalDisabled() ? '免填' : '0-100'"
          controls-position="right"
          class="score-input"
        />
      </el-form-item>
      <el-form-item label="改分理由" required>
        <el-input
          v-model="form.reason"
          type="textarea"
          :rows="3"
          maxlength="255"
          show-word-limit
          placeholder="请填写改分理由（必填，将写入变更留痕）"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="confirm">确定改分</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.change-info {
  margin-bottom: 12px;
}

.change-alert {
  margin-bottom: 12px;
}

.score-input {
  width: 160px;
}
</style>
