<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>

<template>
  <div class="home">
    <el-card shadow="never">
      <h2 class="home-title">管理员首页</h2>
      <p class="home-welcome">{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</p>
      <p class="home-guide">基础数据、选课与成绩管理均已上线：请从左侧菜单进入「成绩审核」处理教师提交的成绩，「成绩异议」处理学生申诉，「操作日志」查看关键操作留痕。</p>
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
