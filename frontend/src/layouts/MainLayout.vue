<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { ArrowDown, Expand, Lock, School, SwitchButton } from '@element-plus/icons-vue'
import { changePassword } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import type { Role } from '@/types/api'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const roleLabel: Record<Role, string> = {
  ADMIN: '管理员',
  TEACHER: '教师',
  STUDENT: '学生',
}

// ---- 响应式：>=992px 固定侧边栏，<992px 抽屉 ----
const desktopQuery = window.matchMedia('(min-width: 992px)')
const isDesktop = ref(desktopQuery.matches)
const drawerVisible = ref(false)

function onBreakpointChange(event: MediaQueryListEvent) {
  isDesktop.value = event.matches
  if (event.matches) {
    drawerVisible.value = false
  }
}

onMounted(() => desktopQuery.addEventListener('change', onBreakpointChange))
onBeforeUnmount(() => desktopQuery.removeEventListener('change', onBreakpointChange))

// 路由变化时收起抽屉，避免遮挡内容
watch(
  () => route.path,
  () => {
    drawerVisible.value = false
  },
)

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

const pageTitle = computed(() => route.meta.title ?? '大学成绩管理系统')

// ---- 顶栏用户下拉 ----
const userInitial = computed(() => auth.user?.realName?.charAt(0) ?? '用')
const displayName = computed(() => auth.user?.realName ?? auth.user?.username ?? '未登录')
const displayRole = computed(() => (auth.role ? roleLabel[auth.role] : ''))

function onUserCommand(command: string) {
  if (command === 'password') {
    openPasswordDialog()
  } else if (command === 'logout') {
    ElMessageBox.confirm('确定要退出登录吗？', '提示', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning',
    })
      .then(() => auth.logout())
      .catch(() => {
        // 用户取消退出
      })
  }
}

// ---- 修改密码对话框 ----
const passwordDialogVisible = ref(false)
const passwordFormRef = ref<FormInstance>()
const passwordSubmitting = ref(false)
const passwordForm = ref({ oldPassword: '', newPassword: '', confirmPassword: '' })

const passwordRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '新密码长度应为 6-32 位', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== passwordForm.value.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

function openPasswordDialog() {
  passwordForm.value = { oldPassword: '', newPassword: '', confirmPassword: '' }
  passwordDialogVisible.value = true
}

async function submitPassword() {
  const formEl = passwordFormRef.value
  if (!formEl) {
    return
  }
  try {
    await formEl.validate()
  } catch {
    return
  }
  passwordSubmitting.value = true
  try {
    await changePassword(passwordForm.value.oldPassword, passwordForm.value.newPassword)
    ElMessage.success('密码修改成功')
    passwordDialogVisible.value = false
  } catch {
    // 错误提示（如「原密码错误」）已由 http 拦截器统一弹出
  } finally {
    passwordSubmitting.value = false
  }
}
</script>

<template>
  <el-container class="layout">
    <!-- 桌面端（>=992px）：固定侧边栏 -->
    <el-aside v-if="isDesktop" width="220px" class="layout-aside">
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
    </el-aside>

    <el-container class="layout-body">
      <el-header class="layout-header">
        <div class="header-left">
          <!-- 移动端（<992px）：汉堡按钮打开抽屉 -->
          <el-button
            v-if="!isDesktop"
            text
            :icon="Expand"
            aria-label="打开菜单"
            @click="drawerVisible = true"
          />
          <span class="page-title">{{ pageTitle }}</span>
        </div>
        <el-dropdown trigger="click" @command="onUserCommand">
          <div class="user-trigger">
            <el-avatar :size="30" class="user-avatar">{{ userInitial }}</el-avatar>
            <span class="user-name">{{ displayName }}</span>
            <el-tag size="small" type="primary">{{ displayRole }}</el-tag>
            <el-icon><ArrowDown /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="password">
                <el-icon><Lock /></el-icon>修改密码
              </el-dropdown-item>
              <el-dropdown-item command="logout" divided>
                <el-icon><SwitchButton /></el-icon>退出登录
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main class="layout-main">
        <router-view />
      </el-main>
    </el-container>

    <!-- 移动端（<992px）：抽屉式侧边栏 -->
    <el-drawer
      v-model="drawerVisible"
      direction="ltr"
      size="240px"
      :with-header="false"
      class="layout-drawer"
    >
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
    </el-drawer>

    <!-- 修改密码对话框 -->
    <el-dialog
      v-model="passwordDialogVisible"
      title="修改密码"
      :width="isDesktop ? '420px' : '92vw'"
      :close-on-click-modal="false"
    >
      <el-form
        ref="passwordFormRef"
        :model="passwordForm"
        :rules="passwordRules"
        label-width="90px"
      >
        <el-form-item label="原密码" prop="oldPassword">
          <el-input
            v-model="passwordForm.oldPassword"
            type="password"
            show-password
            placeholder="请输入原密码"
          />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="passwordForm.newPassword"
            type="password"
            show-password
            placeholder="6-32 位新密码"
          />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="passwordForm.confirmPassword"
            type="password"
            show-password
            placeholder="请再次输入新密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="passwordSubmitting" @click="submitPassword">
          确定
        </el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
}

.layout-aside {
  display: flex;
  flex-direction: column;
  background: #fff;
  border-right: 1px solid var(--el-border-color-light);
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
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 60px;
  background: #fff;
  border-bottom: 1px solid var(--el-border-color-light);
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.page-title {
  font-size: 16px;
  font-weight: 600;
}

.user-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}

.user-avatar {
  background: var(--el-color-primary);
  color: #fff;
}

.user-name {
  font-size: 14px;
}

.layout-main {
  padding: 16px;
  background: #f5f7fa;
  overflow: auto;
}

@media (max-width: 576px) {
  .user-name {
    display: none;
  }
}
</style>
