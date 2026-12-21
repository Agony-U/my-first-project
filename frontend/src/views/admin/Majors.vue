<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { majorApi } from '@/api/major'
import type { Major } from '@/api/major'
import { departmentApi } from '@/api/department'
import type { Department } from '@/api/department'
import type { CrudColumn, FormField } from '@/types/crud'

// 学院下拉数据（后端 size 上限 100，演示数据 3 学院足够）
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

const columns: CrudColumn<Major>[] = [
  { prop: 'code', label: '专业代码', width: 120 },
  { prop: 'name', label: '专业名称', minWidth: 180 },
  { prop: 'departmentId', label: '所属学院', minWidth: 150, formatter: (row) => departmentName(row.departmentId) },
  { prop: 'duration', label: '学制（年）', width: 100 },
]

const formFields: FormField[] = [
  {
    prop: 'departmentId',
    label: '所属学院',
    type: 'select',
    required: true,
    options: () => departments.value.map((d) => ({ label: d.name, value: d.id })),
  },
  { prop: 'code', label: '专业代码', required: true, maxlength: 20, placeholder: '如 080901' },
  { prop: 'name', label: '专业名称', required: true, maxlength: 50, placeholder: '如 计算机科学与技术' },
  { prop: 'duration', label: '学制（年）', type: 'number', required: true, min: 1, max: 8, defaultValue: 4 },
]
</script>

<template>
  <CrudTable
    title="专业"
    search-placeholder="搜索专业代码/名称"
    :columns="columns"
    :form-fields="formFields"
    :api="majorApi"
  />
</template>
