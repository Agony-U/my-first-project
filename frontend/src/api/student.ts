import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 与后端 entity.Student 一致。 */
export interface Student {
  id: number
  userId: number
  studentNo: string
  name: string
  gender: string
  classId: number
  enrollmentYear: number
  status: string
}

/** 与后端 dto.StudentForm 一致。 */
export type StudentForm = {
  studentNo: string
  name: string
  gender: string
  classId: number
  enrollmentYear: number
  status: string
}

/** 分页列表：GET /students → PageResult<Student>。 */
export function list(params: ListParams): Promise<PageResult<Student>> {
  return http.get<PageResult<Student>, PageResult<Student>>('/students', { params })
}

/** 新增：POST /students。 */
export function create(dto: StudentForm): Promise<Student> {
  return http.post<Student, Student>('/students', dto)
}

/** 更新：PUT /students/{id}。 */
export function update(id: number, dto: StudentForm): Promise<Student> {
  return http.put<Student, Student>('/students/' + id, dto)
}

/** 删除：DELETE /students/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/students/' + id)
}

/** 学生管理 api 集合，供 CrudTable 直接使用。 */
export const studentApi = { list, create, update, remove }
