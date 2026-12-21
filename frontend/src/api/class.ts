import http from '@/api/http'
import type { ListParams, PageResult } from '@/types/api'

/** 与后端 entity.ClassInfo 一致。 */
export interface ClassInfo {
  id: number
  majorId: number
  name: string
  grade: number
}

/** 与后端 dto.ClassForm 一致。 */
export type ClassForm = {
  majorId: number
  name: string
  grade: number
}

/** 分页列表：GET /classes → PageResult<ClassInfo>。 */
export function list(params: ListParams): Promise<PageResult<ClassInfo>> {
  return http.get<PageResult<ClassInfo>, PageResult<ClassInfo>>('/classes', { params })
}

/** 新增：POST /classes。 */
export function create(dto: ClassForm): Promise<ClassInfo> {
  return http.post<ClassInfo, ClassInfo>('/classes', dto)
}

/** 更新：PUT /classes/{id}。 */
export function update(id: number, dto: ClassForm): Promise<ClassInfo> {
  return http.put<ClassInfo, ClassInfo>('/classes/' + id, dto)
}

/** 删除：DELETE /classes/{id}。 */
export function remove(id: number): Promise<void> {
  return http.delete<void, void>('/classes/' + id)
}

/** 班级管理 api 集合，供 CrudTable 直接使用。 */
export const classApi = { list, create, update, remove }
