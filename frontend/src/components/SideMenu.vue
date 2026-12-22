<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Close, School } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const props = withDefaults(defineProps<{ showClose?: boolean }>(), { showClose: false })
const emit = defineEmits<{ close: [] }>()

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

// ---- 底部登录身份 ----
const roleLabel: Record<string, string> = { ADMIN: '管理员', TEACHER: '教师', STUDENT: '学生' }
const identityName = computed(() => auth.user?.realName ?? auth.user?.username ?? '未登录')
const identityInitial = computed(() => identityName.value.charAt(0) || '用')
const identitySub = computed(() =>
  [roleLabel[auth.role ?? ''], auth.user?.username].filter(Boolean).join(' · '),
)

function onClose() {
  emit('close')
}

// 移动端抽屉中点击当前已激活菜单不会触发路由变化，这里主动通知父级收起抽屉
function onSelect() {
  if (props.showClose) {
    emit('close')
  }
}
</script>

<template>
  <div class="side-menu">
    <div class="brand">
      <div class="brand-mark" aria-hidden="true">
        <el-icon :size="21"><School /></el-icon>
      </div>
      <div class="brand-text">
        <span class="brand-title">大学成绩管理系统</span>
        <span class="brand-sub">教务管理平台</span>
      </div>
      <button
        v-if="showClose"
        type="button"
        class="brand-close"
        aria-label="关闭导航菜单"
        @click="onClose"
      >
        <el-icon :size="17"><Close /></el-icon>
      </button>
    </div>

    <el-menu :default-active="route.path" router class="layout-menu" @select="onSelect">
      <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path">
        <el-icon><component :is="item.icon" /></el-icon>
        <span>{{ item.title }}</span>
      </el-menu-item>
    </el-menu>

    <div v-if="auth.user" class="side-user">
      <el-avatar :size="32" class="side-avatar">{{ identityInitial }}</el-avatar>
      <div class="side-user-meta">
        <span class="side-user-name">{{ identityName }}</span>
        <span class="side-user-sub">{{ identitySub }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.side-menu {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--surface);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  padding: 16px 14px 14px;
  border-bottom: 1px solid var(--line-soft);
}

.brand-mark {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 38px;
  height: 38px;
  border-radius: 12px;
  color: #fff;
  background: var(--brand-gradient);
  box-shadow: 0 8px 16px -8px rgba(47, 84, 235, 0.7);
}

.brand-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.brand-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-1);
  letter-spacing: 0.01em;
  white-space: nowrap;
  line-height: 1.3;
}

.brand-sub {
  font-size: 11px;
  color: var(--text-3);
  letter-spacing: 0.08em;
  line-height: 1.3;
}

.brand-close {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  margin-left: auto;
  padding: 0;
  border: none;
  border-radius: 9px;
  background: transparent;
  color: var(--text-2);
  cursor: pointer;
  transition: background 0.18s ease, color 0.18s ease;
}

.brand-close:hover {
  background: var(--brand-50);
  color: var(--brand-500);
}

.layout-menu {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 10px;
  border-right: none;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-active-color: var(--brand-600);
  --el-menu-hover-bg-color: var(--brand-50);
  --el-menu-item-font-size: 14px;
  --el-menu-item-height: 44px;
}

.layout-menu :deep(.el-menu-item) {
  position: relative;
  height: 44px;
  line-height: 44px;
  padding: 0 14px;
  margin-bottom: 4px;
  border-radius: 10px;
  color: #45526a;
  font-weight: 500;
  transition: background 0.18s ease, color 0.18s ease;
}

.layout-menu :deep(.el-menu-item .el-icon) {
  width: auto;
  margin-right: 10px;
  font-size: 17px;
}

.layout-menu :deep(.el-menu-item:hover) {
  background: var(--brand-50);
  color: var(--brand-600);
}

.layout-menu :deep(.el-menu-item.is-active) {
  color: var(--brand-600);
  font-weight: 600;
  background: linear-gradient(90deg, #eef2ff 0%, #e7edff 100%);
  box-shadow: inset 0 0 0 1px rgba(47, 84, 235, 0.06);
}

.layout-menu :deep(.el-menu-item.is-active::before) {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  width: 3px;
  height: 18px;
  border-radius: 0 3px 3px 0;
  background: var(--brand-gradient);
  transform: translateY(-50%);
}

.side-user {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  margin: 0 12px 14px;
  padding: 10px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface-soft);
}

.side-avatar {
  flex-shrink: 0;
  background: var(--brand-gradient);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
}

.side-user-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  line-height: 1.3;
}

.side-user-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.side-user-sub {
  font-size: 11.5px;
  color: var(--text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
