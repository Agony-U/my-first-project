import http from '@/api/http'
import type { CourseCategory } from '@/api/course'
import type { ListParams, PageResult } from '@/types/api'

/** 教学班状态（后端中文枚举，空值默认「选课中」）。 */
export type TeachingClassStatus = '选课中' | '进行中' | '已结束'

/** 教学班状态下拉选项。 */
export const TEACHING_CLASS_STATUS_OPTIONS: { label: string; value: TeachingClassStatus }[] = [
  { label: '选课中', value: '选课中' },
  { label: '进行中', value: '进行中' },
  { label: '已结束', value: '已结束' },
]

/** 星期几中文标签（下标 = dayOfWeek - 1）。 */
export const DAY_OF_WEEK_LABELS = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

/** 星期几下拉选项（1-7）。 */
export const DAY_OF_WEEK_OPTIONS = DAY_OF_WEEK_LABELS.map((label, i) => ({ label, value: i + 1 }))

/** 节次下拉选项（1-12）。 */
export const SECTION_OPTIONS = Array.from({ length: 12 }, (_, i) => ({ label: `第${i + 1}节`, value: i + 1 }))

/** 上课时间中文格式化：周X 第a-b节。 */
export function formatClassTime(dayOfWeek: number, startSection: number, endSection: number): string {
  const day = DAY_OF_WEEK_LABELS[dayOfWeek - 1] ?? `周${dayOfWeek}`
  return `${day} 第${startSection}-${endSection}节`
}

/** 与后端 dto.TeachingClassView 一致（字段名/类型逐字对齐）。 */
export interface TeachingClassView {
  id: number
  courseId: number
  courseName: string
  courseCode: string
  credit: number
  category: CourseCategory
  teacherId: number
  teacherName: string
  semesterId: number
  semesterName: string
  capacity: number
  selectedCount: number
  dayOfWeek: number
  startSection: number
  endSection: number
  weeks: string
  location: string
  status: string
}

/** 与后端 dto.TeachingClassForm 一致；status 可空，后端默认「选课中」。 */
export interface TeachingClassForm {
  courseId: number
  teacherId: number
  semesterId: number
  capacity: number
  dayOfWeek: number
  startSection: number
  endSection: number
  weeks: string
  location: string
  status?: string | null
}

/** 与后端 dto.AvailableClassView 一致：当前学期全部教学班 + 已选/冲突/归属/满员标记。
 * 注意：不含 enrollmentId，退选需经 GET /enrollments/my 按 teachingClassId 匹配记录 id。 */
export interface AvailableClassView {
  id: number
  courseId: number
  courseName: string
  courseCode: string
  credit: number
  category: CourseCategory
  teacherId: number
  teacherName: string
  capacity: number
  selectedCount: number
  dayOfWeek: number
  startSection: number
  endSection: number
  weeks: string
  location: string
  status: string
  enrolled: boolean
  conflict: boolean
  eligible: boolean
  full: boolean
}

/** 教学班分页参数：semesterId 可选过滤。 */
export interface TeachingClassListParams extends ListParams {
  semesterId?: number
}

/** 教师我的教学班（桥接端点）：GET /teaching-classes/my → TeachingClassView[]（TEACHER，不分页）。 */
export function my(): Promise<TeachingClassView[]> {
  return http.get<TeachingClassView[], TeachingClassView[]>('/teaching-classes/my')
}

/** 分页列表（ADMIN）：GET /teaching-classes → PageResult<TeachingClassView>。 */
export function list(params: TeachingClassListParams): Promise<PageResult<TeachingClassView>> {
  return http.get<PageResult<TeachingClassView>, PageResult<TeachingClassView>>('/teaching-classes', { params })
}

/** 新增（ADMIN）：POST /teaching-classes。 */
export function create(dto: TeachingClassForm): Promise<unknown> {
  return http.post<unknown, unknown>('/teaching-classes', dto)
}

/** 更新（ADMIN）：PUT /teaching-classes/{id}。 */
export function update(id: number, dto: TeachingClassForm): Promise<unknown> {
  return http.put<unknown, unknown>('/teaching-classes/' + id, dto)
}

/** 删除（ADMIN）：DELETE /teaching-classes/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/teaching-classes/' + id)
}

/** 学生可选列表（STUDENT）：GET /teaching-classes/available → 当前学期全部教学班 + 标记。 */
export function available(): Promise<AvailableClassView[]> {
  return http.get<AvailableClassView[], AvailableClassView[]>('/teaching-classes/available')
}

/** 教学班管理 api 集合，供 CrudTable 直接使用。 */
export const teachingClassApi = { list, create, update, remove }
