<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { COURSE_CATEGORY_LABELS, COURSE_CATEGORY_OPTIONS, courseApi } from '@/api/course'
import type { Course } from '@/api/course'
import { departmentApi } from '@/api/department'
import type { Department } from '@/api/department'
import type { CrudColumn, FormField } from '@/types/crud'

// 开课学院下拉数据（后端 size 上限 100，演示数据 3 学院足够）
const departments = ref<Department[]>([])
onMounted(async () => {
  try {
    const data = await departmentApi.list({ page: 1, size: 100 })
    departments.value = data.records
  } catch {
    // 拦截器已提示
  }
})

function departmentName(id: number): string {
  return departments.value.find((d) => d.id === id)?.name ?? `#${id}`
}

const columns: CrudColumn<Course>[] = [
  { prop: 'code', label: '课程代码', width: 120 },
  { prop: 'name', label: '课程名称', minWidth: 170 },
  { prop: 'credit', label: '学分', width: 80 },
  { prop: 'hours', label: '学时', width: 80 },
  { prop: 'category', label: '课程类别', width: 110, formatter: (row) => COURSE_CATEGORY_LABELS[row.category] ?? row.category },
  { prop: 'departmentId', label: '开课学院', minWidth: 150, formatter: (row) => departmentName(row.departmentId) },
  {
    prop: 'usualWeight',
    label: '权重（平时/实验/期末）',
    width: 190,
    formatter: (row) => `${row.usualWeight}% / ${row.experimentWeight}% / ${row.finalWeight}%`,
  },
]

// 权重自定义校验：单项 0-100，且三项之和必须为 100（即时提示当前合计）
function weightValidator(value: unknown, form: Record<string, any>): string | undefined {
  if (value === null || value === undefined || value === '') {
    return '请输入权重'
  }
  const num = Number(value)
  if (Number.isNaN(num) || num < 0 || num > 100) {
    return '权重必须在 0-100 之间'
  }
  if (!Number.isInteger(num)) {
    return '权重须为整数'
  }
  const sum = Number(form.usualWeight ?? 0) + Number(form.experimentWeight ?? 0) + Number(form.finalWeight ?? 0)
  if (sum !== 100) {
    return `平时+实验+期末权重之和须为 100，当前为 ${sum}`
  }
  return undefined
}

const formFields: FormField[] = [
  { prop: 'code', label: '课程代码', required: true, maxlength: 20, placeholder: '如 CS101' },
  { prop: 'name', label: '课程名称', required: true, maxlength: 100, placeholder: '如 数据结构' },
  { prop: 'credit', label: '学分', type: 'number', required: true, min: 0.5, max: 20, precision: 1, step: 0.5, defaultValue: 2 },
  { prop: 'hours', label: '学时', type: 'number', required: true, min: 1, max: 500, defaultValue: 32 },
  {
    prop: 'category',
    label: '课程类别',
    type: 'select',
    required: true,
    options: COURSE_CATEGORY_OPTIONS,
  },
  {
    prop: 'departmentId',
    label: '开课学院',
    type: 'select',
    required: true,
    options: () => departments.value.map((d) => ({ label: d.name, value: d.id })),
  },
  {
    prop: 'usualWeight',
    label: '平时权重（%）',
    type: 'number',
    required: true,
    min: 0,
    max: 100,
    precision: 0,
    defaultValue: 20,
    validator: weightValidator,
    relatedProps: ['experimentWeight', 'finalWeight'],
  },
  {
    prop: 'experimentWeight',
    label: '实验权重（%）',
    type: 'number',
    required: true,
    min: 0,
    max: 100,
    precision: 0,
    defaultValue: 20,
    validator: weightValidator,
    relatedProps: ['usualWeight', 'finalWeight'],
  },
  {
    prop: 'finalWeight',
    label: '期末权重（%）',
    type: 'number',
    required: true,
    min: 0,
    max: 100,
    precision: 0,
    defaultValue: 60,
    validator: weightValidator,
    relatedProps: ['usualWeight', 'experimentWeight'],
    tip: '三项权重之和须为 100；无实验环节的课程可将实验权重设为 0',
  },
]
</script>

<template>
  <CrudTable
    title="课程"
    search-placeholder="搜索课程代码/名称"
    :columns="columns"
    :form-fields="formFields"
    :api="courseApi"
  />
</template>
