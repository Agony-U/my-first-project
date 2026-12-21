<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { classApi } from '@/api/class'
import type { ClassInfo } from '@/api/class'
import { majorApi } from '@/api/major'
import type { Major } from '@/api/major'
import type { CrudColumn, FormField } from '@/types/crud'

// 专业下拉数据（后端 size 上限 100，演示数据 6 专业足够）
const majors = ref<Major[]>([])
onMounted(async () => {
  try {
    const data = await majorApi.list({ page: 1, size: 100 })
    majors.value = data.records
  } catch {
    // 拦截器已提示
  }
})

function majorName(id: number): string {
  return majors.value.find((m) => m.id === id)?.name ?? `#${id}`
}

const columns: CrudColumn<ClassInfo>[] = [
  { prop: 'name', label: '班级名称', minWidth: 160 },
  { prop: 'majorId', label: '所属专业', minWidth: 180, formatter: (row) => majorName(row.majorId) },
  { prop: 'grade', label: '入学年份', width: 110 },
]

const formFields: FormField[] = [
  {
    prop: 'majorId',
    label: '所属专业',
    type: 'select',
    required: true,
    options: () => majors.value.map((m) => ({ label: m.name, value: m.id })),
  },
  { prop: 'name', label: '班级名称', required: true, maxlength: 50, placeholder: '如 计科2301' },
  {
    prop: 'grade',
    label: '入学年份',
    type: 'number',
    required: true,
    min: 2000,
    max: 2100,
    defaultValue: new Date().getFullYear(),
  },
]
</script>

<template>
  <CrudTable
    title="班级"
    search-placeholder="搜索班级名称"
    :columns="columns"
    :form-fields="formFields"
    :api="classApi"
  />
</template>
