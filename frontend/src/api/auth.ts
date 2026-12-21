import http from '@/api/http'
import type { ChangePasswordRequest, LoginResponse } from '@/types/api'

/** 登录：POST /auth/login → Result<LoginResponse>，拦截器已解包为 LoginResponse。 */
export function login(username: string, password: string): Promise<LoginResponse> {
  return http.post<LoginResponse, LoginResponse>('/auth/login', { username, password })
}

/** 修改密码：PUT /users/password → Result<Void>。 */
export function changePassword(oldPassword: string, newPassword: string): Promise<void> {
  const payload: ChangePasswordRequest = { oldPassword, newPassword }
  return http.put<void, void>('/users/password', payload)
}
