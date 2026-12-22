<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { ArrowDown, Expand, HomeFilled, Lock, SwitchButton } from '@element-plus/icons-vue'
import { changePassword } from '@/api/auth'
import SideMenu from '@/components/SideMenu.vue'
import { useAuthStore } from '@/stores/auth'
import type { Role } from '@/types/api'

const route = useRoute()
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

// 路由切换后，主内容滚动容器回到顶部（浏览器前进/后退的恢复由 router scrollBehavior 处理窗口滚动）
const mainScrollRef = ref<HTMLElement | null>(null)
watch(
  () => route.fullPath,
  async () => {
    await nextTick()
    if (mainScrollRef.value) {
      mainScrollRef.value.scrollTop = 0
    }
  },
)

const pageTitle = computed(() => route.meta.title ?? '大学成绩管理系统')

// ---- 面包屑：首页 / 当前页标题 ----
const homeRoutePath = computed(() => (auth.role === 'ADMIN' ? '/admin/dashboard' : auth.homePath))
const isHomePage = computed(() => route.path === homeRoutePath.value)
const showCurrentCrumb = computed(() => pageTitle.value !== '首页')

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
    <el-aside v-if="isDesktop" width="232px" class="layout-aside">
      <SideMenu />
    </el-aside>

    <el-container class="layout-body">
      <el-header class="layout-header">
        <div class="header-left">
          <!-- 移动端（<992px）：汉堡按钮打开抽屉 -->
          <el-button
            v-if="!isDesktop"
            text
            :icon="Expand"
            class="menu-toggle"
            aria-label="打开导航菜单"
            :aria-expanded="drawerVisible"
            @click="drawerVisible = true"
          />
          <el-breadcrumb separator="/" class="header-breadcrumb">
            <el-breadcrumb-item :to="isHomePage ? undefined : homeRoutePath">
              <span class="crumb-home">
                <el-icon :size="14"><HomeFilled /></el-icon>
                <span>首页</span>
              </span>
            </el-breadcrumb-item>
            <el-breadcrumb-item v-if="showCurrentCrumb">{{ pageTitle }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>

        <el-dropdown trigger="click" @command="onUserCommand">
          <button type="button" class="user-trigger" aria-label="打开用户菜单">
            <el-avatar :size="34" class="user-avatar">{{ userInitial }}</el-avatar>
            <span class="user-meta">
              <span class="user-name">{{ displayName }}</span>
              <span class="user-role">{{ displayRole }}</span>
            </span>
            <el-icon class="user-caret" :size="12"><ArrowDown /></el-icon>
          </button>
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
        <div ref="mainScrollRef" class="layout-scroll">
          <div class="layout-content">
            <router-view v-slot="{ Component }">
              <transition name="page-fade" mode="out-in">
                <component :is="Component" :key="route.path" />
              </transition>
            </router-view>
          </div>
        </div>
      </el-main>
    </el-container>

    <!-- 移动端（<992px）：抽屉式侧边栏 -->
    <el-drawer
      v-model="drawerVisible"
      direction="ltr"
      size="min(280px, 84vw)"
      :with-header="false"
      title="导航菜单"
      class="layout-drawer"
    >
      <SideMenu show-close @close="drawerVisible = false" />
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
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
  background: var(--app-bg);
}

.layout-aside {
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border-right: 1px solid var(--line);
}

.layout-body {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  height: 100%;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: var(--layout-header-height);
  padding: 0 clamp(14px, 2vw, 28px);
  background: rgba(255, 255, 255, 0.94);
  border-bottom: 1px solid var(--line);
  position: relative;
  z-index: 5;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  min-width: 0;
}

.menu-toggle {
  width: 38px;
  height: 38px;
  margin-left: -6px;
  border-radius: 10px;
  color: var(--text-1);
  font-size: 19px;
}

.menu-toggle:hover {
  background: var(--brand-50);
  color: var(--brand-500);
}

.header-breadcrumb {
  display: flex;
  align-items: center;
  min-width: 0;
  white-space: nowrap;
  font-size: 14px;
}

.crumb-home {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.header-breadcrumb :deep(.el-breadcrumb__inner) {
  color: var(--text-2);
  font-weight: 500;
}

.header-breadcrumb :deep(.el-breadcrumb__inner.is-link:hover) {
  color: var(--brand-500);
}

.header-breadcrumb :deep(.el-breadcrumb__separator) {
  margin: 0 9px;
  color: #c3ccda;
  font-weight: 400;
}

.header-breadcrumb :deep(.el-breadcrumb__item:last-child .el-breadcrumb__inner) {
  color: var(--text-1);
  font-weight: 600;
  max-width: min(46vw, 420px);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-trigger {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  padding: 4px 11px 4px 4px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  cursor: pointer;
  color: inherit;
  font: inherit;
  transition: border-color 0.18s ease, box-shadow 0.18s ease, background 0.18s ease;
}

.user-trigger:hover {
  border-color: var(--brand-200);
  background: #fbfcff;
  box-shadow: 0 8px 20px -16px rgba(47, 84, 235, 0.7);
}

.user-avatar {
  flex-shrink: 0;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  font-size: 14px;
  box-shadow: 0 6px 12px -8px rgba(47, 84, 235, 0.8);
}

.user-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
  line-height: 1.25;
}

.user-name {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-1);
}

.user-role {
  font-size: 11px;
  color: var(--text-3);
  letter-spacing: 0.02em;
}

.user-caret {
  color: var(--text-3);
}

.layout-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 0;
  overflow: hidden;
  background: var(--app-bg);
}

.layout-scroll {
  flex: 1;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 22px 26px 36px;
}

.layout-content {
  width: 100%;
  max-width: var(--layout-content-max);
  margin: 0 auto;
}

@media (max-width: 1200px) {
  .layout-scroll {
    padding: 20px 20px 32px;
  }
}

@media (max-width: 991px) {
  .layout-header {
    padding: 0 14px;
    gap: 10px;
  }

  .layout-scroll {
    padding: 16px 14px 26px;
  }
}

@media (max-width: 575px) {
  .layout-header {
    padding: 0 12px;
  }

  .layout-scroll {
    padding: 12px 10px 22px;
  }

  .user-trigger {
    gap: 2px;
    padding: 2px;
    border-color: transparent;
    background: transparent;
  }

  .user-trigger:hover {
    background: var(--brand-50);
    box-shadow: none;
  }

  .user-meta {
    display: none;
  }

  .user-caret {
    display: none;
  }

  .header-breadcrumb :deep(.el-breadcrumb__separator) {
    margin: 0 6px;
  }
}
</style>
