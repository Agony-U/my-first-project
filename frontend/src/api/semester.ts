import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 与后端 entity.Semester 一致。 */
export interface Semester {
  id: number
  name: string
  startDate: string
  endDate: string
  selectionStart: string | null
  selectionEnd: string | null
  isCurrent: number
}

/** 与后端 dto.SemesterForm 一致。 */
export type SemesterForm = {
  name: string
  startDate: string
  endDate: string
  selectionStart?: string | null
  selectionEnd?: string | null
  isCurrent: number
}

/** 分页列表：GET /semesters → PageResult<Semester>。 */
export function list(params: ListParams): Promise<PageResult<Semester>> {
  return http.get<PageResult<Semester>, PageResult<Semester>>('/semesters', { params })
}

/** 新增：POST /semesters。 */
export function create(dto: SemesterForm): Promise<Semester> {
  return http.post<Semester, Semester>('/semesters', dto)
}

/** 更新：PUT /semesters/{id}。 */
export function update(id: number, dto: SemesterForm): Promise<Semester> {
  return http.put<Semester, Semester>('/semesters/' + id, dto)
}

/** 删除：DELETE /semesters/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/semesters/' + id)
}

/** 学期管理 api 集合，供 CrudTable 直接使用。 */
export const semesterApi = { list, create, update, remove }
