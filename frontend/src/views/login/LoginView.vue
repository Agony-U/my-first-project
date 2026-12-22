<script setup lang="ts">
import { nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  ChatDotSquare,
  EditPen,
  Lock,
  Reading,
  School,
  Setting,
  TrendCharts,
  User,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { sanitizeRedirect } from '@/utils/redirect'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

// ---- 品牌面板卖点 ----
const highlights = [
  {
    icon: EditPen,
    title: '成绩全流程闭环',
    desc: '录入、审核、发布与修改留痕，每一个关键节点都清晰可见',
  },
  {
    icon: TrendCharts,
    title: '数据洞察更直观',
    desc: 'GPA 趋势、分数分布与学院对比，一屏掌握教学全貌',
  },
  {
    icon: ChatDotSquare,
    title: '成绩异议可追溯',
    desc: '学生发起、教师答复、教务复核，每次处理都有据可查',
  },
]

// ---- 演示账号（密码均为 123456） ----
const DEMO_PASSWORD = '123456'
const demoAccounts = [
  { label: '管理员', username: 'admin', icon: Setting, tint: '#eef2ff', color: '#2f54eb' },
  { label: '教师', username: 'T001', icon: Reading, tint: '#e3f7f5', color: '#0d9488' },
  { label: '学生', username: '2023010102', icon: User, tint: '#fff3e2', color: '#d97706' },
]

function fillDemo(username: string) {
  form.username = username
  form.password = DEMO_PASSWORD
  nextTick(() => {
    formRef.value?.clearValidate(['username', 'password'])
  })
}

async function onSubmit() {
  if (loading.value) {
    return
  }
  const formEl = formRef.value
  if (!formEl) {
    return
  }
  try {
    await formEl.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    await auth.login(form.username.trim(), form.password)
    ElMessage.success('登录成功')
    // ?redirect= 仅接受站内相对路径（以 / 开头、非 //、非 /login 开头），否则回落到角色首页
    const target = sanitizeRedirect(route.query.redirect) ?? auth.homePath
    await router.replace(target)
  } catch {
    // 错误提示（如「用户名或密码错误」）已由 http 拦截器统一弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-shell">
      <!-- 品牌面板：>=900px 显示，窄屏只保留表单 -->
      <section class="brand-panel" aria-label="产品介绍">
        <div class="brand-inner">
          <div class="brand-top">
            <div class="brand-logo" aria-hidden="true">
              <el-icon :size="24"><School /></el-icon>
            </div>
            <div class="brand-name">
              <span class="brand-name-main">大学成绩管理系统</span>
              <span class="brand-name-sub">教务管理平台</span>
            </div>
          </div>

          <div class="brand-hero">
            <span class="brand-kicker">成绩管理 · 数据洞察</span>
            <h2 class="brand-headline">
              让每一份成绩<br />
              <span>清晰、可信、可追溯</span>
            </h2>
            <p class="brand-desc">
              面向学生、教师与教务人员的全流程成绩管理平台，从成绩录入、审核到统计分析、异议处理，一站式完成。
            </p>
          </div>

          <ul class="brand-points">
            <li v-for="point in highlights" :key="point.title" class="brand-point">
              <span class="point-icon">
                <el-icon :size="18"><component :is="point.icon" /></el-icon>
              </span>
              <div class="point-text">
                <strong>{{ point.title }}</strong>
                <span>{{ point.desc }}</span>
              </div>
            </li>
          </ul>

          <p class="brand-foot">江西理工大学 · 工业软件学院</p>
        </div>
      </section>

      <!-- 登录表单区 -->
      <section class="login-main">
        <div class="login-mobile-brand">
          <div class="mobile-logo" aria-hidden="true">
            <el-icon :size="21"><School /></el-icon>
          </div>
          <div class="mobile-brand-text">
            <strong>大学成绩管理系统</strong>
            <span>江西理工大学 · 工业软件学院</span>
          </div>
        </div>

        <div class="login-panel">
          <div class="login-header">
            <span class="login-eyebrow">欢迎回来</span>
            <h1 class="login-title">登录大学成绩管理系统</h1>
            <p class="login-subtitle">请输入账号和密码，进入你的工作空间</p>
          </div>

          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            label-position="top"
            size="large"
            class="login-form"
            @keyup.enter="onSubmit"
          >
            <el-form-item label="用户名" prop="username">
              <el-input
                v-model="form.username"
                :prefix-icon="User"
                placeholder="请输入用户名"
                autocomplete="username"
                clearable
              />
            </el-form-item>
            <el-form-item label="密码" prop="password">
              <el-input
                v-model="form.password"
                :prefix-icon="Lock"
                type="password"
                show-password
                placeholder="请输入密码"
                autocomplete="current-password"
              />
            </el-form-item>
            <el-form-item>
              <el-button
                type="primary"
                size="large"
                class="login-button"
                :loading="loading"
                @click="onSubmit"
              >
                登 录
              </el-button>
            </el-form-item>
          </el-form>

          <div class="demo-block">
            <div class="demo-head">
              <span class="demo-title">演示账号</span>
              <span class="demo-hint">点击自动填充 · 密码均为 123456</span>
            </div>
            <div class="demo-list">
              <button
                v-for="demo in demoAccounts"
                :key="demo.username"
                type="button"
                class="demo-item"
                :aria-label="'填入' + demo.label + '演示账号 ' + demo.username"
                @click="fillDemo(demo.username)"
              >
                <span class="demo-top">
                  <span
                    class="demo-avatar"
                    :style="{ background: demo.tint, color: demo.color }"
                    aria-hidden="true"
                  >
                    <el-icon :size="15"><component :is="demo.icon" /></el-icon>
                  </span>
                  <span class="demo-label">{{ demo.label }}</span>
                </span>
                <span class="demo-username">{{ demo.username }}</span>
              </button>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  min-height: 100dvh;
  padding: 28px;
  background:
    radial-gradient(1100px 620px at 6% 8%, #dfe8ff 0%, rgba(223, 232, 255, 0) 62%),
    radial-gradient(900px 560px at 96% 96%, #e6ecff 0%, rgba(230, 236, 255, 0) 62%),
    var(--app-bg);
}

.login-shell {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  width: 100%;
  max-width: 1180px;
  border-radius: 28px;
  overflow: hidden;
  background: var(--surface);
  box-shadow: var(--shadow-pop);
}

/* ---------- 左侧品牌面板 ---------- */
.brand-panel {
  position: relative;
  display: flex;
  overflow: hidden;
  padding: 42px 48px 34px;
  color: #fff;
  background: var(--brand-gradient-deep);
}

.brand-panel::before {
  content: '';
  position: absolute;
  top: -170px;
  right: -150px;
  width: 440px;
  height: 440px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(107, 140, 255, 0.55) 0%, rgba(107, 140, 255, 0) 68%);
  pointer-events: none;
}

.brand-panel::after {
  content: '';
  position: absolute;
  left: -140px;
  bottom: -180px;
  width: 380px;
  height: 380px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(76, 110, 245, 0.42) 0%, rgba(76, 110, 245, 0) 70%);
  pointer-events: none;
}

.brand-inner {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
}

.brand-top {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-logo {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 44px;
  height: 44px;
  border-radius: 13px;
  color: #fff;
  background: rgba(255, 255, 255, 0.14);
  border: 1px solid rgba(255, 255, 255, 0.22);
}

.brand-name {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.brand-name-main {
  font-size: 17px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.brand-name-sub {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.62);
  letter-spacing: 0.16em;
}

.brand-hero {
  margin-top: auto;
  padding-top: 46px;
}

.brand-kicker {
  display: inline-flex;
  align-items: center;
  padding: 5px 12px;
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.16);
  font-size: 12px;
  letter-spacing: 0.08em;
  color: #dbe4ff;
}

.brand-headline {
  margin: 20px 0 0;
  font-size: clamp(30px, 3vw, 42px);
  line-height: 1.28;
  font-weight: 700;
  letter-spacing: 0.01em;
}

.brand-headline span {
  color: #b9c8ff;
}

.brand-desc {
  max-width: 440px;
  margin: 18px 0 0;
  font-size: 14px;
  line-height: 1.8;
  color: rgba(226, 233, 255, 0.78);
}

.brand-points {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 30px 0 0;
  padding: 0;
  list-style: none;
}

.brand-point {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px 14px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.07);
  border: 1px solid rgba(255, 255, 255, 0.1);
}

.point-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.12);
  color: #c9d6ff;
}

.point-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.point-text strong {
  font-size: 14px;
  font-weight: 600;
  color: #fff;
}

.point-text span {
  font-size: 12.5px;
  line-height: 1.6;
  color: rgba(220, 229, 255, 0.72);
}

.brand-foot {
  margin: 26px 0 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: rgba(200, 213, 255, 0.55);
}

/* ---------- 右侧表单区 ---------- */
.login-main {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 44px 48px;
  background: var(--surface);
}

.login-mobile-brand {
  display: none;
}

.login-panel {
  width: 100%;
  max-width: 380px;
}

.login-header {
  margin-bottom: 24px;
}

.login-eyebrow {
  display: inline-block;
  margin-bottom: 8px;
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--brand-500);
}

.login-title {
  margin: 0;
  font-size: 26px;
  line-height: 1.35;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-1);
}

.login-subtitle {
  margin: 10px 0 0;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--text-2);
}

.login-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.login-form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  font-size: 13px;
  font-weight: 500;
  color: #3b4860;
}

.login-form :deep(.el-input__wrapper) {
  min-height: 46px;
  padding: 1px 14px;
  border-radius: 11px;
  background: #fbfcff;
  box-shadow: 0 0 0 1px var(--line) inset;
  transition: box-shadow 0.18s ease, background 0.18s ease;
}

.login-form :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--brand-200) inset;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  background: #fff;
  box-shadow: 0 0 0 1px var(--brand-500) inset, 0 0 0 3px rgba(47, 84, 235, 0.1);
}

.login-form :deep(.el-input__inner) {
  height: 44px;
  font-size: 14px;
}

.login-button {
  width: 100%;
  height: 46px;
  border: none;
  border-radius: 11px;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.08em;
  background: var(--brand-gradient);
  box-shadow: 0 12px 24px -14px rgba(47, 84, 235, 0.9);
}

.login-button:hover,
.login-button:focus-visible {
  background: var(--brand-gradient);
  filter: brightness(1.04);
}

/* ---------- 演示账号 ---------- */
.demo-block {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1px dashed var(--line);
}

.demo-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 4px 8px;
  margin-bottom: 10px;
}

.demo-title {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-2);
}

.demo-hint {
  font-size: 11.5px;
  color: var(--text-3);
}

.demo-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.demo-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 7px;
  min-width: 0;
  padding: 10px 10px 9px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: #fbfcff;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.18s ease, background 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
}

.demo-item:hover {
  border-color: var(--brand-200);
  background: #fff;
  box-shadow: 0 10px 20px -18px rgba(47, 84, 235, 0.8);
  transform: translateY(-1px);
}

.demo-top {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.demo-avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 26px;
  height: 26px;
  border-radius: 8px;
}

.demo-label {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-1);
  white-space: nowrap;
}

.demo-username {
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace;
  font-size: 11.5px;
  line-height: 1.3;
  color: var(--text-2);
}

@media (max-width: 1080px) {
  .brand-panel {
    padding: 34px 34px 28px;
  }

  .login-main {
    padding: 36px 34px;
  }

  .brand-hero {
    padding-top: 36px;
  }

  .brand-desc {
    font-size: 13.5px;
  }
}

/* ---------- 窄屏（<900px）：只显示表单 ---------- */
@media (max-width: 899px) {
  .login-page {
    align-items: flex-start;
    justify-content: center;
    padding: 0;
    background: #f2f6fd;
  }

  .login-shell {
    display: flex;
    flex-direction: column;
    align-items: center;
    width: 100%;
    max-width: none;
    min-height: 100vh;
    min-height: 100dvh;
    border-radius: 0;
    background: transparent;
    box-shadow: none;
  }

  .brand-panel {
    display: none;
  }

  .login-main {
    flex: 1;
    justify-content: flex-start;
    width: 100%;
    padding: 30px 18px 40px;
    background:
      radial-gradient(600px 300px at 50% -60px, #e1eaff 0%, rgba(225, 234, 255, 0) 70%),
      #f2f6fd;
  }

  .login-mobile-brand {
    display: flex;
    align-items: center;
    gap: 10px;
    width: 100%;
    max-width: 420px;
    margin-bottom: 18px;
  }

  .mobile-logo {
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
    width: 40px;
    height: 40px;
    border-radius: 12px;
    color: #fff;
    background: var(--brand-gradient);
    box-shadow: 0 10px 18px -10px rgba(47, 84, 235, 0.7);
  }

  .mobile-brand-text {
    display: flex;
    flex-direction: column;
    gap: 2px;
    line-height: 1.3;
  }

  .mobile-brand-text strong {
    font-size: 15px;
    font-weight: 600;
    color: var(--text-1);
  }

  .mobile-brand-text span {
    font-size: 11.5px;
    color: var(--text-3);
  }

  .login-panel {
    max-width: 420px;
    padding: 30px 26px 24px;
    border: 1px solid #e8eef8;
    border-radius: 22px;
    background: var(--surface);
    box-shadow: var(--shadow-card);
  }

  .login-header {
    margin-bottom: 20px;
  }

  .login-title {
    font-size: 23px;
  }
}

@media (max-width: 400px) {
  .login-main {
    padding: 22px 14px 32px;
  }

  .login-panel {
    padding: 24px 18px 20px;
    border-radius: 18px;
  }

  .login-title {
    font-size: 21px;
  }

  .demo-list {
    grid-template-columns: 1fr;
    gap: 6px;
  }

  .demo-item {
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    padding: 8px 11px;
  }
}
</style>
