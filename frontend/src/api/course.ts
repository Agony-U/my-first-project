import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 课程类别（schema 英文枚举）。 */
export type CourseCategory = 'PUBLIC_REQUIRED' | 'MAJOR_REQUIRED' | 'MAJOR_ELECTIVE' | 'PUBLIC_ELECTIVE'

/** 课程类别中文映射（表格显示与表单选项共用）。 */
export const COURSE_CATEGORY_LABELS: Record<CourseCategory, string> = {
  PUBLIC_REQUIRED: '公共必修',
  MAJOR_REQUIRED: '专业必修',
  MAJOR_ELECTIVE: '专业选修',
  PUBLIC_ELECTIVE: '公共选修',
}

/** 课程类别下拉选项。 */
export const COURSE_CATEGORY_OPTIONS = (Object.keys(COURSE_CATEGORY_LABELS) as CourseCategory[]).map(
  (value) => ({ label: COURSE_CATEGORY_LABELS[value], value }),
)

/** 与后端 entity.Course 一致。 */
export interface Course {
  id: number
  code: string
  name: string
  credit: number
  hours: number
  category: CourseCategory
  departmentId: number
  usualWeight: number
  experimentWeight: number
  finalWeight: number
}

/** 与后端 dto.CourseForm 一致。 */
export type CourseForm = {
  code: string
  name: string
  credit: number
  hours: number
  category: CourseCategory
  departmentId: number
  usualWeight: number
  experimentWeight: number
  finalWeight: number
}

/** 分页列表：GET /courses → PageResult<Course>。 */
export function list(params: ListParams): Promise<PageResult<Course>> {
  return http.get<PageResult<Course>, PageResult<Course>>('/courses', { params })
}

/** 新增：POST /courses。 */
export function create(dto: CourseForm): Promise<Course> {
  return http.post<Course, Course>('/courses', dto)
}

/** 更新：PUT /courses/{id}。 */
export function update(id: number, dto: CourseForm): Promise<Course> {
  return http.put<Course, Course>('/courses/' + id, dto)
}

/** 删除：DELETE /courses/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/courses/' + id)
}

/** 课程管理 api 集合，供 CrudTable 直接使用。 */
export const courseApi = { list, create, update, remove }
