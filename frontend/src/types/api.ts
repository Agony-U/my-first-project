/** 与后端 com.jxust.grade.common.Result 一致：code=0 成功；401 未认证；403 无权限；400 业务错误；500 服务器错误。 */
export interface Result<T> {
  code: number
  message: string
  data: T
}

/** 与后端 PageResult 一致：?page=1&size=10 → data{records,total,page,size}。 */
export interface PageResult<T> {
  records: T[]
  total: number
  page: number
  size: number
}

export type Role = 'ADMIN' | 'TEACHER' | 'STUDENT'

/** 与后端 dto.UserInfo 一致（不含密码）。 */
export interface UserInfo {
  id: number
  username: string
  realName: string
  role: Role
}

/** 与后端 dto.LoginResponse 一致。 */
export interface LoginResponse {
  token: string
  user: UserInfo
}

/** 与后端 dto.ChangePasswordRequest 一致。 */
export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}
