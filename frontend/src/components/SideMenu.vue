<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { School } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

// ---- 按角色生成菜单：路由表中带 icon+title 且角色匹配的子路由 ----
interface MenuItem {
  path: string
  title: string
  icon: string
}

const menuItems = computed<MenuItem[]>(() => {
  const root = router.options.routes.find((item) => item.path === '/')
  const children = root?.children ?? []
  const role = auth.role
  return children.flatMap((child) => {
    const meta = child.meta
    if (!meta?.icon || !meta.title) {
      return []
    }
    if (meta.roles && (!role || !meta.roles.includes(role))) {
      return []
    }
    return [{ path: '/' + child.path, title: meta.title, icon: meta.icon }]
  })
})
</script>

<template>
  <div class="side-menu">
    <div class="brand">
      <el-icon :size="22"><School /></el-icon>
      <span>成绩管理系统</span>
    </div>
    <el-menu :default-active="route.path" router class="layout-menu">
      <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path">
        <el-icon><component :is="item.icon" /></el-icon>
        <span>{{ item.title }}</span>
      </el-menu-item>
    </el-menu>
  </div>
</template>

<style scoped>
.side-menu {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 60px;
  padding: 0 16px;
  font-size: 16px;
  font-weight: 600;
  color: var(--el-color-primary);
  border-bottom: 1px solid var(--el-border-color-lighter);
  white-space: nowrap;
}

.layout-menu {
  flex: 1;
  border-right: none;
  overflow-y: auto;
}
</style>
