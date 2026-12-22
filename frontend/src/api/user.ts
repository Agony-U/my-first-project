import http from '@/api/http'

// 管理员重置登录密码（仅 ADMIN）。后端固定恢复为初始密码 123456。
// 该调用参数只有 userId，不涉及密码。
export function resetPassword(userId: number): Promise<void> {
  return http.post<void, void>('/users/' + userId + '/reset-password')
}
