import { createPinia } from 'pinia'

/** 全局唯一 pinia 实例：main.ts 安装；http 拦截器与路由守卫显式传入，避免循环依赖时序问题。 */
export const pinia = createPinia()
