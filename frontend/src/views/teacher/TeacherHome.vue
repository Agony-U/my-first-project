<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ChatDotSquare, Reading, TrendCharts } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

const entries = [
  { title: '我的教学班', desc: '查看任课班级，录入与提交成绩', icon: Reading, path: '/teacher/my-classes' },
  { title: '班级统计', desc: '分数分布、及格率与成绩排名，导出成绩表', icon: TrendCharts, path: '/teacher/class-stats' },
  { title: '成绩异议', desc: '处理学生申诉，必要时转教务决定', icon: ChatDotSquare, path: '/teacher/appeals' },
]

function go(path: string) {
  void router.push(path)
}
</script>

<template>
  <div class="home">
    <el-card shadow="never">
      <h2 class="home-title">教师首页</h2>
      <p class="home-welcome">{{ auth.user?.realName }}，欢迎使用大学成绩管理系统。</p>
      <p class="home-guide">请从下方入口或左侧菜单进入：在「我的教学班」录入与提交成绩，在「班级统计」查看分布与排名，在「成绩异议」处理学生申诉。</p>
    </el-card>

    <el-row :gutter="12" class="entry-cards">
      <el-col v-for="e in entries" :key="e.path" :xs="24" :sm="8">
        <el-card shadow="hover" class="entry-card" @click="go(e.path)">
          <el-icon :size="30" class="entry-icon"><component :is="e.icon" /></el-icon>
          <div class="entry-title">{{ e.title }}</div>
          <div class="entry-desc">{{ e.desc }}</div>
        </el-card>
      </el-col>
    </el-row>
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

.entry-cards {
  margin-top: 12px;
  row-gap: 12px;
}

.entry-card {
  text-align: center;
  cursor: pointer;
}

.entry-icon {
  color: var(--el-color-primary);
}

.entry-title {
  font-size: 16px;
  font-weight: 600;
  margin: 8px 0 4px;
}

.entry-desc {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>