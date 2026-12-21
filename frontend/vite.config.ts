import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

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
  },
})
