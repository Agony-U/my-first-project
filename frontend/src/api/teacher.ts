import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 与后端 entity.Teacher 一致。 */
export interface Teacher {
  id: number
  userId: number
  teacherNo: string
  name: string
  gender: string
  title: string
  departmentId: number
}

/** 与后端 dto.TeacherForm 一致。 */
export type TeacherForm = {
  teacherNo: string
  name: string
  gender: string
  title: string
  departmentId: number
}

/** 分页列表：GET /teachers → PageResult<Teacher>。 */
export function list(params: ListParams): Promise<PageResult<Teacher>> {
  return http.get<PageResult<Teacher>, PageResult<Teacher>>('/teachers', { params })
}

/** 新增：POST /teachers。 */
export function create(dto: TeacherForm): Promise<Teacher> {
  return http.post<Teacher, Teacher>('/teachers', dto)
}

/** 更新：PUT /teachers/{id}。 */
export function update(id: number, dto: TeacherForm): Promise<Teacher> {
  return http.put<Teacher, Teacher>('/teachers/' + id, dto)
}

/** 删除：DELETE /teachers/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/teachers/' + id)
}

/** 教师管理 api 集合，供 CrudTable 直接使用。 */
export const teacherApi = { list, create, update, remove }
