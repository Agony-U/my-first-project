<script setup lang="ts">
import { computed } from 'vue'
import { Compass, Lock } from '@element-plus/icons-vue'

const props = withDefaults(
  defineProps<{
    code: '403' | '404'
    title: string
  }>(),
  { title: '' },
)

const badge = computed(() => (props.code === '403' ? '权限不足' : '页面未找到'))
const badgeIcon = computed(() => (props.code === '403' ? Lock : Compass))
const hint = computed(() =>
  props.code === '403'
    ? '当前账号没有访问该页面的权限。如需访问，请联系管理员，或切换到具备相应权限的账号。'
    : '你访问的链接可能已失效，或页面已被移动。请检查地址是否正确，或返回首页重新开始。',
)
</script>

<template>
  <div class="error-page">
    <section class="error-card" role="alert">
      <div class="error-visual" aria-hidden="true">
        <span class="error-orbit error-orbit--one"></span>
        <span class="error-orbit error-orbit--two"></span>
        <span class="error-code">{{ code }}</span>
        <span class="error-visual-label">大学成绩管理系统</span>
      </div>

      <div class="error-content">
        <span class="error-badge">
          <el-icon :size="14"><component :is="badgeIcon" /></el-icon>
          {{ badge }}
        </span>
        <h1 class="error-title">{{ title }}</h1>
        <p class="error-desc">{{ hint }}</p>
        <div class="error-actions">
          <slot />
        </div>
        <p class="error-foot">错误代码 {{ code }} · 如持续出现，请联系教务管理员</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.error-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: calc(100vh - var(--layout-header-height) - 58px);
  padding: 12px 0;
}

.error-card {
  display: grid;
  grid-template-columns: minmax(0, 0.85fr) minmax(0, 1.15fr);
  width: 100%;
  max-width: 920px;
  overflow: hidden;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 24px;
  box-shadow: var(--shadow-pop);
}

/* ---- 左侧视觉区 ---- */
.error-visual {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 340px;
  overflow: hidden;
  color: #fff;
  background: var(--brand-gradient-deep);
}

.error-orbit {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}

.error-orbit--one {
  top: -80px;
  left: -70px;
  width: 240px;
  height: 240px;
  background: radial-gradient(circle, rgba(107, 140, 255, 0.55) 0%, rgba(107, 140, 255, 0) 70%);
}

.error-orbit--two {
  right: -90px;
  bottom: -110px;
  width: 280px;
  height: 280px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  box-shadow: inset 0 0 0 34px rgba(255, 255, 255, 0.03);
}

.error-code {
  position: relative;
  z-index: 1;
  font-size: 128px;
  font-weight: 800;
  line-height: 1;
  letter-spacing: -0.04em;
  font-variant-numeric: tabular-nums;
  color: #fff;
  text-shadow: 0 18px 50px rgba(5, 14, 50, 0.45);
}

.error-visual-label {
  position: relative;
  z-index: 1;
  margin-top: 18px;
  padding: 5px 14px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  border-radius: 999px;
  font-size: 12px;
  letter-spacing: 0.14em;
  color: rgba(226, 233, 255, 0.82);
}

/* ---- 右侧文案区 ---- */
.error-content {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  padding: 44px 48px;
}

.error-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 11px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  color: var(--brand-600);
  background: var(--brand-50);
  border: 1px solid #dbe4ff;
}

.error-title {
  margin: 16px 0 0;
  font-size: 26px;
  font-weight: 700;
  line-height: 1.4;
  letter-spacing: -0.01em;
  color: var(--text-1);
}

.error-desc {
  margin: 12px 0 0;
  max-width: 420px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--text-2);
}

.error-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 26px;
}

.error-actions :deep(.el-button) {
  height: 40px;
  margin-left: 0;
  padding: 0 20px;
  border-radius: 10px;
}

.error-foot {
  margin: 26px 0 0;
  font-size: 12px;
  color: var(--text-3);
}

@media (max-width: 760px) {
  .error-card {
    grid-template-columns: 1fr;
    max-width: 460px;
    border-radius: 20px;
  }

  .error-visual {
    min-height: 170px;
    padding: 22px 0 18px;
  }

  .error-code {
    font-size: 84px;
  }

  .error-visual-label {
    display: none;
  }

  .error-content {
    align-items: center;
    padding: 26px 22px 30px;
    text-align: center;
  }

  .error-title {
    margin-top: 12px;
    font-size: 20px;
  }

  .error-desc {
    font-size: 13.5px;
  }

  .error-actions {
    justify-content: center;
    width: 100%;
    margin-top: 20px;
  }

  .error-foot {
    margin-top: 18px;
  }
}
</style>
