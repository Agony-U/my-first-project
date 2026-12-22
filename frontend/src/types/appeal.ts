/** 异议状态（schema.sql grade_appeal.status 枚举）。 */
export type AppealStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED'

export const APPEAL_STATUS_LABELS: Record<AppealStatus, string> = {
  PENDING: '待处理',
  ACCEPTED: '已认可',
  REJECTED: '已驳回',
}

/** el-tag type：PENDING 橙 / ACCEPTED 绿 / REJECTED 红（brief 规格）。 */
export const APPEAL_STATUS_TAG_TYPES: Record<AppealStatus, 'warning' | 'success' | 'danger'> = {
  PENDING: 'warning',
  ACCEPTED: 'success',
  REJECTED: 'danger',
}

/** 与后端 dto.AppealView 逐字段对齐：含课程 id、当前三个分项与课程权重，供教务改分弹窗按原分预填（关联数据缺失时可为 null）。 */
export interface AppealView {
  id: number
  gradeId: number
  studentId: number | null
  studentNo: string | null
  studentName: string | null
  courseId: number | null
  courseName: string | null
  totalScore: number | null
  usualScore: number | null
  experimentScore: number | null
  finalScore: number | null
  usualWeight: number | null
  experimentWeight: number | null
  finalWeight: number | null
  reason: string
  status: AppealStatus
  teacherOpinion: string | null
  reply: string | null
  handlerId: number | null
  createdAt: string
  handledAt: string | null
}

/** 与后端 entity.GradeAppeal 对齐：POST /appeals、teacher-handle、admin-handle 返回异议实体。 */
export interface GradeAppeal {
  id: number
  gradeId: number
  studentId: number
  reason: string
  status: AppealStatus
  teacherOpinion: string | null
  reply: string | null
  handlerId: number | null
  createdAt: string
  handledAt: string | null
}

/** POST /appeals（dto.AppealRequest）：学生对本人已发布成绩提异议，每条成绩限一条。 */
export interface AppealRequest {
  gradeId: number
  reason: string
}

/** POST /appeals/{id}/teacher-handle（dto.TeacherHandleRequest）：reject=true 驳回必填 text；false 认可转教务必填 text（仍 PENDING）。 */
export interface TeacherHandleRequest {
  reject: boolean
  text?: string | null
}

/** POST /appeals/{id}/admin-handle（dto.AdminHandleRequest）：accept=true 须三分数+reply（先改分留痕再认可）；false 驳回 reply 必填。 */
export interface AdminHandleRequest {
  accept: boolean
  reply?: string | null
  usualScore?: number | null
  experimentScore?: number | null
  finalScore?: number | null
}
