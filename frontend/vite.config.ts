import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * 手工分包：把体积最大的几家依赖从业务代码中拆出来，利用浏览器长缓存并消除 >500kB 警告。
 * - Vue 生态（vue / @vue / vue-router / pinia / @vueuse）→ vue-vendor
 * - Element Plus → element-plus-0 / 1 / 2 …（按模块依赖拓扑序切块，见下方说明）+ element-plus-icons
 * - ECharts（按需注册）→ echarts，渲染引擎 zrender 独立成块
 * - 其余第三方运行时依赖 → vendor
 *
 * 为什么 Element Plus 不按「表格 / 表单 / 反馈」这类组件族手工分组？
 * 组件之间存在大量交叉引用（form ↔ table ↔ tooltip ↔ button …），按目录分组会让
 * Rollup 报 "Circular chunk" 警告，并可能破坏模块初始化顺序。这里改为在构建配置加载时
 * 读取已安装的 element-plus/es 源码做一次轻量的静态分析：
 *   1. 从 es/index.mjs 出发收集实际可达的 .mjs 模块及其包内相对 import/export 边；
 *   2. 深度优先后序遍历得到「依赖在前、使用者在后」的拓扑序（Element Plus 2.9 的模块图无环）；
 *   3. 按拓扑序切成若干连续段，每段约 1MB 源码（压缩后约 300～400kB）。
 * 因为跨块的依赖只可能是「后块 → 前块」，块之间天然不会形成循环引用；
 * 每个块都低于 500kB，且 Element Plus 升级后分包会自动重新计算，无需维护组件名单。
 */
const EP_CHUNK_RAW_BUDGET = 1000 * 1024

function buildElementPlusChunks(): Map<string, string> {
  const chunksByModule = new Map<string, string>()
  try {
    const esRoot = fileURLToPath(new URL('./node_modules/element-plus/es', import.meta.url))

    // 1. 收集 element-plus/es 下的全部 .mjs 模块
    const files: string[] = []
    const walk = (dir: string): void => {
      for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
        const full = path.join(dir, entry.name)
        if (entry.isDirectory()) walk(full)
        else if (entry.name.endsWith('.mjs')) files.push(full)
      }
    }
    walk(esRoot)
    const fileSet = new Set(files)

    // 2. 解析包内相对 import / export-from 依赖（裸模块如 vue、axios 忽略）
    const deps = new Map<string, string[]>()
    for (const file of files) {
      const source = fs.readFileSync(file, 'utf8')
      const importRe = /(?:import|export)\s+(?:[^'";]*?\s+from\s+)?['"]([^'"]+)['"]/g
      const targets: string[] = []
      let match: RegExpExecArray | null
      while ((match = importRe.exec(source))) {
        const specifier = match[1]
        if (!specifier.startsWith('.')) continue
        const resolved = path.resolve(path.dirname(file), specifier)
        if (fileSet.has(resolved)) targets.push(resolved)
      }
      deps.set(file, targets)
    }

    // 3. 从官方入口深度优先后序遍历：依赖先于使用者入队，得到拓扑序
    const esEntry = path.join(esRoot, 'index.mjs')
    if (!fileSet.has(esEntry)) return chunksByModule
    const visited = new Set<string>()
    const topological: string[] = []
    const visit = (file: string): void => {
      if (visited.has(file)) return
      visited.add(file)
      for (const dep of deps.get(file) ?? []) visit(dep)
      topological.push(file)
    }
    visit(esEntry)

    // 4. 沿拓扑序连续切块（控制原始字节数），并记录 modulePath → chunk 名称
    let bucket = 0
    let bucketBytes = 0
    for (const file of topological) {
      const bytes = fs.statSync(file).size
      if (bucketBytes > 0 && bucketBytes + bytes > EP_CHUNK_RAW_BUDGET) {
        bucket += 1
        bucketBytes = 0
      }
      const modulePath = 'element-plus/es/' + path.relative(esRoot, file).replace(/\\/g, '/')
      chunksByModule.set(modulePath, 'element-plus-' + bucket)
      bucketBytes += bytes
    }
  } catch (error) {
    // 分析失败不影响构建：未知的 Element Plus 模块会回退到 element-plus-misc
    console.warn('[manualChunks] Element Plus 模块依赖分析失败，回退为单块：', error)
  }
  return chunksByModule
}

const EP_CHUNKS = buildElementPlusChunks()

function manualChunks(id: string): string | undefined {
  const normalized = id.replace(/\\/g, '/')
  const marker = '/node_modules/'
  const nmIndex = normalized.lastIndexOf(marker)
  if (nmIndex === -1) {
    return undefined
  }
  const modulePath = normalized.slice(nmIndex + marker.length)

  // ---- Element Plus 图标（所有图标在一个入口文件里，单独成块）----
  if (modulePath.startsWith('@element-plus/icons-vue/')) {
    return 'element-plus-icons'
  }

  // ---- Element Plus：按依赖拓扑序切出的若干块 + 全量样式 ----
  if (modulePath.startsWith('element-plus/')) {
    // 入口里直接 import 的 element-plus/dist/index.css 单独成 CSS 块
    if (modulePath === 'element-plus/dist/index.css') {
      return 'element-plus-style'
    }
    return EP_CHUNKS.get(modulePath) ?? 'element-plus-misc'
  }

  // ---- ECharts：按需注册后的核心 + 三类图表合计约 370KB，单独成块；渲染引擎 zrender 再独立。
  // 二者拆开时 Rollup 会报告 charts <-> core 的循环 chunk（图表安装模块与核心注册表互相引用），
  // 合并为一个 echarts 块即可避免该告警；若后续图表变多超过 500KB，再按依赖方向细拆。
  if (modulePath.startsWith('echarts/')) {
    return 'echarts'
  }
  if (modulePath.startsWith('zrender/')) {
    return 'zrender'
  }

  // ---- Vue 生态 ----
  if (
    modulePath.startsWith('vue/') ||
    modulePath.startsWith('@vue/') ||
    modulePath.startsWith('vue-router/') ||
    modulePath.startsWith('pinia/') ||
    modulePath.startsWith('@vueuse/') ||
    modulePath.startsWith('vue-demi/')
  ) {
    return 'vue-vendor'
  }

  // ---- 其余运行时依赖（axios、dayjs、lodash-es、async-validator 等）----
  return 'vendor'
}

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    host: '127.0.0.1',
    port: 5173,
    watch: {
      // Windows 下原子写（临时目录+rename）会产生瞬时 .tmpdir/.tmp，
      // 原生 FSWatcher  watch 这些瞬时文件会 EBUSY 崩溃；忽略之。
      ignored: ['**/*.tmp', '**/*.tmpdir', '**/*.tmpdir/**', '**/.*.tmp*/**'],
    },
    proxy: {
      // 后端控制器自带 /api 前缀：保留路径，不做 rewrite
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    rollupOptions: {
      output: {
        manualChunks,
      },
    },
  },
})
