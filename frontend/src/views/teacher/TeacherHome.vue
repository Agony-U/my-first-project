<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>

<template>
  <div class="home">
    <el-card shadow="never">
      <h2 class="home-title">教师首页</h2>
      <p class="home-welcome">{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</p>
      <p class="home-guide">请从左侧菜单进入「我的教学班」录入与提交成绩，在「成绩异议」处理学生申诉；成绩统计将在后续版本上线。</p>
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
