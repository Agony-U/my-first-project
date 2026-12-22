<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { studentApi } from '@/api/student'
import type { Student } from '@/api/student'
import { resetPassword } from '@/api/user'
import { classApi } from '@/api/class'
import type { ClassInfo } from '@/api/class'
import type { CrudColumn, FormField } from '@/types/crud'

// 班级下拉数据（后端 size 上限 100，演示数据 12 班级足够）
const classes = ref<ClassInfo[]>([])
const resettingId = ref<number | null>(null)

/** 管理员确认后把学生登录密码恢复为初始密码 123456。 */
async function onResetPassword(row: Student) {
  try {
    await ElMessageBox.confirm(
      `确定将 ${row.name}（${row.studentNo}）的登录密码重置为初始密码 123456 吗？重置后请提醒本人尽快修改密码。`,
      '重置登录密码',
      { type: 'warning', confirmButtonText: '确定重置', cancelButtonText: '取消' },
    )
  } catch {
    return // 用户取消
  }
  if (resettingId.value !== null) return
  resettingId.value = row.id
  try {
    await resetPassword(row.userId)
    ElMessage.success(`已重置 ${row.name} 的登录密码为 123456`)
    resettingId.value = null
  } catch {
    // 拦截器已提示
  } finally {
    resettingId.value = null
  }
}
onMounted(async () => {
  try {
    const data = await classApi.list({ page: 1, size: 100 })
    classes.value = data.records
  } catch {
    // 拦截器已提示
  }
})

function className(id: number): string {
  return classes.value.find((c) => c.id === id)?.name ?? `#${id}`
}

const columns: CrudColumn<Student>[] = [
  { prop: 'studentNo', label: '学号', width: 140 },
  { prop: 'name', label: '姓名', width: 110 },
  { prop: 'gender', label: '性别', width: 70 },
  { prop: 'classId', label: '所属班级', minWidth: 140, formatter: (row) => className(row.classId) },
  { prop: 'enrollmentYear', label: '入学年份', width: 100 },
  { prop: 'status', label: '学籍状态', width: 100 },
]

const formFields: FormField[] = [
  {
    prop: 'studentNo',
    label: '学号',
    required: true,
    maxlength: 20,
    placeholder: '如 2023010101',
    tip: '将同时创建以学号为账号的登录用户，初始密码 123456',
  },
  { prop: 'name', label: '姓名', required: true, maxlength: 50, placeholder: '请输入学生姓名' },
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
  {
    prop: 'classId',
    label: '所属班级',
    type: 'select',
    required: true,
    options: () => classes.value.map((c) => ({ label: c.name, value: c.id })),
  },
  {
    prop: 'enrollmentYear',
    label: '入学年份',
    type: 'number',
    required: true,
    min: 2000,
    max: 2100,
    defaultValue: new Date().getFullYear(),
  },
  {
    prop: 'status',
    label: '学籍状态',
    type: 'select',
    required: true,
    defaultValue: '在读',
    options: [
      { label: '在读', value: '在读' },
      { label: '休学', value: '休学' },
      { label: '毕业', value: '毕业' },
    ],
  },
]
</script>

<template>
  <CrudTable
    title="学生"
    search-placeholder="搜索学号/姓名"
    :columns="columns"
    :form-fields="formFields"
    :api="studentApi"
    :action-width="220"
  >
    <template #row-actions="{ row }">
      <el-button
        link
        type="warning"
        :loading="resettingId === row.id"
        :disabled="resettingId !== null && resettingId !== row.id"
        @click="onResetPassword(row)"
      >
        重置密码
      </el-button>
    </template>
  </CrudTable>
</template>
