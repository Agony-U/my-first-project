<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>

<template>
  <div class="home">
    <el-card shadow="never">
      <h2 class="home-title">学生首页</h2>
      <p class="home-welcome">{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</p>
      <p class="home-guide">请从左侧菜单进入「我的成绩」查看已发布成绩与 GPA，对成绩有疑问可提交异议，并在「我的异议」跟踪处理进展。</p>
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

.home-guide {
  margin: 12px 0 0;
  color: #606266;
  line-height: 1.7;
}
</style>
