<script setup lang="ts">
import { useRouter } from 'vue-router'
import { HomeFilled } from '@element-plus/icons-vue'
import ErrorPage from '@/components/ErrorPage.vue'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

function goHome() {
  void router.push(auth.isLoggedIn ? auth.homePath : '/login')
}
</script>

<template>
  <ErrorPage code="404" title="抱歉，您访问的页面不存在">
    <el-button type="primary" size="large" :icon="HomeFilled" @click="goHome">返回首页</el-button>
  </ErrorPage>
</template>
