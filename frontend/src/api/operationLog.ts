import http from '@/api/http'
import type { PageResult } from '@/types/api'
import type { OperationLogView } from '@/types/operationLog'

/** 操作日志分页参数：module 可选过滤（当前后端仅「成绩管理」「成绩异议」两类）。 */
export interface OperationLogListParams {
  page: number
  size: number
  module?: string
}

/** 只读分页：GET /operation-logs → PageResult<OperationLogView>（仅 ADMIN）。 */
export function page(params: OperationLogListParams): Promise<PageResult<OperationLogView>> {
  return http.get<PageResult<OperationLogView>, PageResult<OperationLogView>>('/operation-logs', { params })
}
