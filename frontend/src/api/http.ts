import axios from 'axios'
import type { AxiosError, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { pinia } from '@/stores'
import { useAuthStore } from '@/stores/auth'
import { canCarryRedirect } from '@/utils/redirect'
import type { Result } from '@/types/api'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

// 请求拦截：从 auth store 取 token，附加 Authorization: Bearer <token>
http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const auth = useAuthStore(pinia)
  if (auth.token) {
    config.headers.Authorization = 'Bearer ' + auth.token
  }
  return config
})

function isResult(value: unknown): value is Result<unknown> {
  return typeof value === 'object' && value !== null && typeof (value as Result<unknown>).code === 'number'
}

function handleUnauthorized(message?: string) {
  const auth = useAuthStore(pinia)
  auth.clear()
  ElMessage.error(message || '登录已过期，请重新登录')
  const current = router.currentRoute.value
  if (current.path !== '/login') {
    // 携带当前页面地址，重新登录后回到原页面（登录页/403/404 不带）
    const query = canCarryRedirect(current.path) ? { redirect: current.fullPath } : undefined
    void router.push({ path: '/login', query })
  }
}

// 响应拦截：统一处理 Result 约定并解包
http.interceptors.response.use(
  (response: AxiosResponse) => {
    const body: unknown = response.data
    // 非 Result 响应（如文件流/blob）原样返回完整 AxiosResponse：
    // 此类调用方须以 http.get<Blob, AxiosResponse<Blob>>(...) 声明并从 .data 取流，
    // 不能依赖第二泛型直接拿到 Blob（拦截器对 Result 解包、对非 Result 不解包）。
    if (!isResult(body)) {
      return response
    }
    // 情形 a：HTTP 200 但业务码非 0
    if (body.code === 0) {
      // 成功：直接返回 data（解包）；调用方以 axios 第二泛型声明真实返回类型
      return body.data as unknown as AxiosResponse
    }
    if (body.code === 401) {
      handleUnauthorized(body.message)
    } else {
      ElMessage.error(body.message || '请求失败')
    }
    return Promise.reject(new Error(body.message || '请求失败'))
  },
  // 情形 b：HTTP 4xx/5xx，error.response.data 为 Result JSON（导出端点可能是 blob 包裹的 JSON）
  (error: AxiosError<Result<unknown> | Blob>) => {
    const response = error.response
    if (response) {
      // 导出容错（Task3 Minor#3）：responseType=blob 时错误体是 Blob，type 含 json 则读文本解析业务 message
      if (response.data instanceof Blob && response.data.type.includes('json')) {
        const status = response.status
        void response.data
          .text()
          .then((text) => {
            let parsed: Result<unknown> | null = null
            try {
              parsed = JSON.parse(text) as Result<unknown>
            } catch {
              // 非 JSON 文本：回退 HTTP 状态提示
            }
            if (status === 401 || parsed?.code === 401) {
              handleUnauthorized(parsed?.message)
              return
            }
            ElMessage.error(parsed?.message || '请求失败（HTTP ' + status + '）')
          })
          .catch(() => ElMessage.error('请求失败（HTTP ' + status + '）'))
        return Promise.reject(error)
      }
      const body = isResult(response.data) ? response.data : undefined
      if (response.status === 401 || body?.code === 401) {
        handleUnauthorized(body?.message)
      } else {
        ElMessage.error(body?.message || '请求失败（HTTP ' + response.status + '）')
      }
    } else {
      ElMessage.error('网络异常，请检查网络连接')
    }
    return Promise.reject(error)
  },
)

export default http
