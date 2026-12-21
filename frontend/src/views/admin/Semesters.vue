<script setup lang="ts">
import CrudTable from '@/components/CrudTable.vue'
import { semesterApi } from '@/api/semester'
import type { Semester } from '@/api/semester'
import type { CrudColumn, FormField } from '@/types/crud'

// 后端 LocalDateTime 序列化为 ISO 格式（2025-09-01T08:00:00），显示时去掉 T
function formatDateTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

const columns: CrudColumn<Semester>[] = [
  { prop: 'name', label: '学期名称', width: 140 },
  { prop: 'startDate', label: '开始日期', width: 120 },
  { prop: 'endDate', label: '结束日期', width: 120 },
  { prop: 'selectionStart', label: '选课开始', width: 170, formatter: (row) => formatDateTime(row.selectionStart) },
  { prop: 'selectionEnd', label: '选课结束', width: 170, formatter: (row) => formatDateTime(row.selectionEnd) },
  { prop: 'isCurrent', label: '当前学期', width: 100, formatter: (row) => (row.isCurrent === 1 ? '是' : '否') },
]

const formFields: FormField[] = [
  { prop: 'name', label: '学期名称', required: true, maxlength: 20, placeholder: '如 2025-2026-1' },
  { prop: 'startDate', label: '开始日期', type: 'date', required: true, relatedProps: ['endDate'] },
  {
    prop: 'endDate',
    label: '结束日期',
    type: 'date',
    required: true,
    validator: (value, form) => {
      if (value && form.startDate && String(value) < String(form.startDate)) {
        return '结束日期不能早于开始日期'
      }
      return undefined
    },
  },
  { prop: 'selectionStart', label: '选课开始', type: 'datetime', relatedProps: ['selectionEnd'] },
  {
    prop: 'selectionEnd',
    label: '选课结束',
    type: 'datetime',
    validator: (value, form) => {
      if (value && form.selectionStart && String(value) < String(form.selectionStart)) {
        return '选课结束时间不能早于选课开始时间'
      }
      return undefined
    },
  },
  {
    prop: 'isCurrent',
    label: '当前学期',
    type: 'switch',
    defaultValue: 0,
    tip: '设为当前学期后，原当前学期将自动取消（同一时间仅一个当前学期）',
  },
]
</script>

<template>
  <CrudTable
    title="学期"
    search-placeholder="搜索学期名称"
    :columns="columns"
    :form-fields="formFields"
    :api="semesterApi"
  />
</template>
