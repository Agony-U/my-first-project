import http from '@/api/http'
import type { PageResult } from '@/types/api'
import type {
  AdminHandleRequest,
  AppealRequest,
  AppealStatus,
  AppealView,
  GradeAppeal,
  TeacherHandleRequest,
} from '@/types/appeal'

/** 异议分页参数：status 可选过滤（学生本人 / 教师本人班 / 教务全部）。 */
export interface AppealListParams {
  page: number
  size: number
  status?: AppealStatus
}

/** 学生提交异议：POST /appeals（仅本人 PUBLISHED 成绩，每条成绩限一条）→ GradeAppeal。 */
export function create(dto: AppealRequest): Promise<GradeAppeal> {
  return http.post<GradeAppeal, GradeAppeal>('/appeals', dto)
}

/** 分页列表：GET /appeals → PageResult<AppealView>。 */
export function page(params: AppealListParams): Promise<PageResult<AppealView>> {
  return http.get<PageResult<AppealView>, PageResult<AppealView>>('/appeals', { params })
}

/** 教师处理：POST /appeals/{id}/teacher-handle（驳回 REJECTED / 认可转教务仍 PENDING）→ GradeAppeal。 */
export function teacherHandle(id: number, dto: TeacherHandleRequest): Promise<GradeAppeal> {
  return http.post<GradeAppeal, GradeAppeal>('/appeals/' + id + '/teacher-handle', dto)
}

/** 教务处理：POST /appeals/{id}/admin-handle（认可先改分留痕再 ACCEPTED / 驳回 REJECTED）→ GradeAppeal。 */
export function adminHandle(id: number, dto: AdminHandleRequest): Promise<GradeAppeal> {
  return http.post<GradeAppeal, GradeAppeal>('/appeals/' + id + '/admin-handle', dto)
}
