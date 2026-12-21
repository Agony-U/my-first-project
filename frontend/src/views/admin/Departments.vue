<script setup lang="ts">
import CrudTable from '@/components/CrudTable.vue'
import { departmentApi } from '@/api/department'
import type { Department } from '@/api/department'
import type { CrudColumn, FormField } from '@/types/crud'

const columns: CrudColumn<Department>[] = [
  { prop: 'code', label: '学院代码', width: 140 },
  { prop: 'name', label: '学院名称', minWidth: 200 },
]

const formFields: FormField[] = [
  { prop: 'code', label: '学院代码', required: true, maxlength: 20, placeholder: '如 CS' },
  { prop: 'name', label: '学院名称', required: true, maxlength: 50, placeholder: '如 计算机学院' },
]
</script>

<template>
  <CrudTable
    title="学院"
    search-placeholder="搜索学院代码/名称"
    :columns="columns"
    :form-fields="formFields"
    :api="departmentApi"
  />
</template>
