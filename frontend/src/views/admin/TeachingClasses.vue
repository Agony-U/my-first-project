<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { courseApi } from '@/api/course'
import type { Course } from '@/api/course'
import { teacherApi } from '@/api/teacher'
import type { Teacher } from '@/api/teacher'
import { semesterApi } from '@/api/semester'
import type { Semester } from '@/api/semester'
import {
  DAY_OF_WEEK_OPTIONS,
  SECTION_OPTIONS,
  TEACHING_CLASS_STATUS_OPTIONS,
  formatClassTime,
  teachingClassApi,
} from '@/api/teachingClass'
import type { TeachingClassForm, TeachingClassView } from '@/api/teachingClass'
import type { CrudApi, CrudColumn, FormField } from '@/types/crud'
import type { ListParams, PageResult } from '@/types/api'
import { formatWeeks } from '@/utils/format'

// 课程/教师/学期下拉数据（后端 size 上限 100，全量拉取）
const courses = ref<Course[]>([])
const teachers = ref<Teacher[]>([])
const semesters = ref<Semester[]>([])
onMounted(async () => {
  try {
    const [c, t, s] = await Promise.all([
      courseApi.list({ page: 1, size: 100 }),
      teacherApi.list({ page: 1, size: 100 }),
      semesterApi.list({ page: 1, size: 100 }),
    ])
    courses.value = c.records
    teachers.value = t.records
    semesters.value = s.records
  } catch {
    // 拦截器已提示
  }
})

const columns: CrudColumn<TeachingClassView>[] = [
  { prop: 'courseName', label: '课程名称', minWidth: 150 },
  { prop: 'courseCode', label: '课程代码', width: 110 },
  { prop: 'teacherName', label: '教师', width: 100 },
  { prop: 'semesterName', label: '学期', minWidth: 150 },
  {
    prop: 'dayOfWeek',
    label: '上课时间',
    minWidth: 180,
    formatter: (row) => `${formatClassTime(row.dayOfWeek, row.startSection, row.endSection)} ${formatWeeks(row.weeks)}`,
  },
  { prop: 'location', label: '地点', minWidth: 110 },
  { prop: 'capacity', label: '容量', width: 80 },
  { prop: 'selectedCount', label: '已选人数', width: 95 },
  { prop: 'status', label: '状态', width: 90 },
]

// 跨字段校验：开始节次不能大于结束节次（两字段互相联动重验）
function sectionOrderValidator(_value: unknown, form: Record<string, any>): string | undefined {
  const start = Number(form.startSection)
  const end = Number(form.endSection)
  if (Number.isFinite(start) && Number.isFinite(end) && start > end) {
    return '开始节次不能大于结束节次'
  }
  return undefined
}

// final-fix F1：教学班一旦有选课记录，后端会拒绝修改课程/学期/任课教师。
// 视图字段 selectedCount 即实际选课人数，用它在前端直接锁定这三个身份字段并给出提示。
// （TeachingClassView 暂无成绩相关字段，因此不做「已有成绩」判断。）
function isIdentityLocked(_model: Record<string, any>, row: Record<string, any> | null): boolean {
  return Number(row?.selectedCount ?? 0) > 0
}

function identityLockTip(_model: Record<string, any>, row: Record<string, any> | null): string | undefined {
  const count = Number(row?.selectedCount ?? 0)
  if (!row || count <= 0) {
    return undefined
  }
  return '该教学班已有 ' + count + ' 人选课，课程、学期与任课教师已锁定，不可修改；容量、上课时间、地点与状态仍可调整。'
}

const formFields: FormField[] = [
  {
    prop: 'courseId',
    label: '课程',
    type: 'select',
    required: true,
    disabledOnEdit: isIdentityLocked,
    tip: identityLockTip,
    options: () => courses.value.map((c) => ({ label: `${c.name}（${c.code}）`, value: c.id })),
  },
  {
    prop: 'teacherId',
    label: '教师',
    type: 'select',
    required: true,
    disabledOnEdit: isIdentityLocked,
    options: () => teachers.value.map((t) => ({ label: `${t.name}（${t.teacherNo}）`, value: t.id })),
  },
  {
    prop: 'semesterId',
    label: '学期',
    type: 'select',
    required: true,
    disabledOnEdit: isIdentityLocked,
    options: () => semesters.value.map((s) => ({ label: s.name, value: s.id })),
  },
  { prop: 'capacity', label: '容量', type: 'number', required: true, min: 1, precision: 0, defaultValue: 50 },
  { prop: 'dayOfWeek', label: '星期几', type: 'select', required: true, options: DAY_OF_WEEK_OPTIONS },
  {
    prop: 'startSection',
    label: '开始节次',
    type: 'select',
    required: true,
    options: SECTION_OPTIONS,
    validator: sectionOrderValidator,
    relatedProps: ['endSection'],
  },
  {
    prop: 'endSection',
    label: '结束节次',
    type: 'select',
    required: true,
    options: SECTION_OPTIONS,
    validator: sectionOrderValidator,
    relatedProps: ['startSection'],
  },
  { prop: 'weeks', label: '上课周次', required: true, maxlength: 20, placeholder: '如 1-16' },
  { prop: 'location', label: '上课地点', maxlength: 100, placeholder: '如 教学楼A101' },
  {
    prop: 'status',
    label: '状态',
    type: 'select',
    options: TEACHING_CLASS_STATUS_OPTIONS,
    defaultValue: '选课中',
    tip: '留空默认「选课中」',
  },
]

// 后端 /teaching-classes 分页不支持 keyword：搜索时取全量（size=100）按课程/教师/学期名客户端过滤再分页
const api: CrudApi<TeachingClassView, TeachingClassForm> = {
  create: teachingClassApi.create,
  update: teachingClassApi.update,
  remove: teachingClassApi.remove,
  async list(params: ListParams): Promise<PageResult<TeachingClassView>> {
    const kw = params.keyword?.trim().toLowerCase()
    if (!kw) {
      return teachingClassApi.list({ page: params.page, size: params.size })
    }
    const all = await teachingClassApi.list({ page: 1, size: 100 })
    const matched = all.records.filter((r) =>
      [r.courseName, r.courseCode, r.teacherName, r.semesterName].some((v) =>
        v.toLowerCase().includes(kw),
      ),
    )
    const start = (params.page - 1) * params.size
    return {
      records: matched.slice(start, start + params.size),
      total: matched.length,
      page: params.page,
      size: params.size,
    }
  },
}
</script>

<template>
  <CrudTable
    title="教学班"
    search-placeholder="搜索课程/教师/学期"
    :columns="columns"
    :form-fields="formFields"
    :api="api"
  />
</template>
