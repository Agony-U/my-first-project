/** 与后端 dto.OperationLogView 逐字段对齐（GET /api/operation-logs，仅 ADMIN）。 */
export interface OperationLogView {
  id: number
  operatorId: number | null
  operatorName: string | null
  module: string
  action: string
  detail: string | null
  ip: string | null
  createdAt: string
}

/** 当前后端 @Log 仅覆盖这两类模块（成绩审核/改分、异议教师/教务处理），下拉选项与之对齐。 */
export const OPERATION_LOG_MODULE_OPTIONS = [
  { label: '成绩管理', value: '成绩管理' },
  { label: '成绩异议', value: '成绩异议' },
]
