<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { teacherApi } from '@/api/teacher'
import type { Teacher } from '@/api/teacher'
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

const columns: CrudColumn<Teacher>[] = [
  { prop: 'teacherNo', label: '工号', width: 120 },
  { prop: 'name', label: '姓名', width: 110 },
  { prop: 'gender', label: '性别', width: 70 },
  { prop: 'title', label: '职称', width: 110 },
  { prop: 'departmentId', label: '所属学院', minWidth: 160, formatter: (row) => departmentName(row.departmentId) },
]

const formFields: FormField[] = [
  {
    prop: 'teacherNo',
    label: '工号',
    required: true,
    maxlength: 20,
    placeholder: '如 T001',
    tip: '将同时创建以工号为账号的登录用户，初始密码 123456',
  },
  { prop: 'name', label: '姓名', required: true, maxlength: 50, placeholder: '请输入教师姓名' },
  {
    prop: 'gender',
    label: '性别',
    type: 'radio',
    required: true,
    defaultValue: '男',
    options: [
      { label: '男', value: '男' },
      { label: '女', value: '女' },
    ],
  },
  { prop: 'title', label: '职称', maxlength: 20, placeholder: '如 教授/副教授/讲师' },
  {
    prop: 'departmentId',
    label: '所属学院',
    type: 'select',
    required: true,
    options: () => departments.value.map((d) => ({ label: d.name, value: d.id })),
  },
]
</script>

<template>
  <CrudTable
    title="教师"
    search-placeholder="搜索工号/姓名"
    :columns="columns"
    :form-fields="formFields"
    :api="teacherApi"
  />
</template>
