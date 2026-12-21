import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 选课记录状态中文映射（schema 英文枚举）。 */
export const ENROLLMENT_STATUS_LABELS: Record<string, string> = {
  SELECTED: '已选',
  WITHDRAWN: '已退选',
}

/** 与后端 dto.EnrollmentView 一致（字段名/类型逐字对齐）。 */
export interface EnrollmentView {
  id: number
  studentId: number
  studentNo: string
  studentName: string
  teachingClassId: number
  courseId: number
  courseName: string
  courseCode: string
  teacherName: string
  semesterId: number
  semesterName: string
  dayOfWeek: number
  startSection: number
  endSection: number
  weeks: string
  location: string
  status: string
  isRetake: number
  selectedAt: string
}

/** 与后端 dto.ScheduleItem 一致：课表网格单元。 */
export interface ScheduleItem {
  enrollmentId: number
  teachingClassId: number
  courseName: string
  teacherName: string
  dayOfWeek: number
  startSection: number
  endSection: number
  weeks: string
  location: string
}

/** 与后端 dto.ScheduleView 一致：当前学期课表。 */
export interface ScheduleView {
  semesterName: string
  items: ScheduleItem[]
}

/** 与后端 dto.EnrollRequest 一致：学生 id 由后端从 JWT 取，前端绝不传 studentId。 */
export interface EnrollRequest {
  teachingClassId: number
}

/** 选课名单分页参数：teachingClassId 可选过滤（教师仅限本人班，越权由后端 403）。 */
export interface EnrollmentListParams extends ListParams {
  teachingClassId?: number
}

/** 选课（STUDENT）：POST /enrollments。 */
export function enroll(dto: EnrollRequest): Promise<unknown> {
  return http.post<unknown, unknown>('/enrollments', dto)
}

/** 退选（STUDENT）：DELETE /enrollments/{id}，id 为选课记录 id。 */
export function withdraw(id: number): Promise<void> {
  return http.delete<void, void>('/enrollments/' + id)
}

/** 我的选课（STUDENT）：GET /enrollments/my → 全量列表（后端非分页）。 */
export function my(): Promise<EnrollmentView[]> {
  return http.get<EnrollmentView[], EnrollmentView[]>('/enrollments/my')
}

/** 我的课表（STUDENT）：GET /enrollments/schedule。 */
export function schedule(): Promise<ScheduleView> {
  return http.get<ScheduleView, ScheduleView>('/enrollments/schedule')
}

/** 按教学班查选课名单（ADMIN/TEACHER）：GET /enrollments?teachingClassId=... 分页。 */
export function listByClass(params: EnrollmentListParams): Promise<PageResult<EnrollmentView>> {
  return http.get<PageResult<EnrollmentView>, PageResult<EnrollmentView>>('/enrollments', { params })
}