import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 与后端 entity.Major 一致。 */
export interface Major {
  id: number
  departmentId: number
  code: string
  name: string
  duration: number
}

/** 与后端 dto.MajorForm 一致。 */
export type MajorForm = {
  departmentId: number
  code: string
  name: string
  duration: number
}

/** 分页列表：GET /majors → PageResult<Major>。 */
export function list(params: ListParams): Promise<PageResult<Major>> {
  return http.get<PageResult<Major>, PageResult<Major>>('/majors', { params })
}

/** 新增：POST /majors。 */
export function create(dto: MajorForm): Promise<Major> {
  return http.post<Major, Major>('/majors', dto)
}

/** 更新：PUT /majors/{id}。 */
export function update(id: number, dto: MajorForm): Promise<Major> {
  return http.put<Major, Major>('/majors/' + id, dto)
}

/** 删除：DELETE /majors/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/majors/' + id)
}

/** 专业管理 api 集合，供 CrudTable 直接使用。 */
export const majorApi = { list, create, update, remove }
