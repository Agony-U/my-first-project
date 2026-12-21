import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 与后端 entity.Department 一致。 */
export interface Department {
  id: number
  code: string
  name: string
}

/** 与后端 dto.DepartmentForm 一致。 */
export type DepartmentForm = {
  code: string
  name: string
}

/** 分页列表：GET /departments → PageResult<Department>。 */
export function list(params: ListParams): Promise<PageResult<Department>> {
  return http.get<PageResult<Department>, PageResult<Department>>('/departments', { params })
}

/** 新增：POST /departments。 */
export function create(dto: DepartmentForm): Promise<Department> {
  return http.post<Department, Department>('/departments', dto)
}

/** 更新：PUT /departments/{id}。 */
export function update(id: number, dto: DepartmentForm): Promise<Department> {
  return http.put<Department, Department>('/departments/' + id, dto)
}

/** 删除：DELETE /departments/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/departments/' + id)
}

/** 学院管理 api 集合，供 CrudTable 直接使用。 */
export const departmentApi = { list, create, update, remove }
