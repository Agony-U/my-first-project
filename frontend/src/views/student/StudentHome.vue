<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>

<template>
  <div class="home">
    <el-card shadow="never">
      <h2 class="home-title">学生首页</h2>
      <p class="home-welcome">{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</p>
      <el-empty description="功能模块建设中：成绩查询、课表与异议申诉等将在后续任务实现" />
    </el-card>
  </div>
</template>

<style scoped>
.home-title {
  margin: 0 0 8px;
  font-size: 18px;
}

.home-welcome {
  margin: 0;
  color: #606266;
}
</style>
