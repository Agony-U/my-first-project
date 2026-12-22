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
  <ErrorPage code="403" title="抱歉，您没有权限访问该页面">
    <el-button type="primary" size="large" :icon="HomeFilled" @click="goHome">返回首页</el-button>
  </ErrorPage>
</template>
