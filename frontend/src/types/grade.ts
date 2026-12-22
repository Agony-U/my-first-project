/** 成绩状态（schema.sql grade.status 枚举）：DRAFT 录入中 / SUBMITTED 待审核 / PUBLISHED 已发布。 */
export type GradeStatus = 'DRAFT' | 'SUBMITTED' | 'PUBLISHED'

export const GRADE_STATUS_LABELS: Record<GradeStatus, string> = {
  DRAFT: '草稿',
  SUBMITTED: '待审核',
  PUBLISHED: '已发布',
}

/** el-tag type：DRAFT 灰 / SUBMITTED 橙 / PUBLISHED 绿（brief 规格）。 */
export const GRADE_STATUS_TAG_TYPES: Record<GradeStatus, 'info' | 'warning' | 'success'> = {
  DRAFT: 'info',
  SUBMITTED: 'warning',
  PUBLISHED: 'success',
}

/**
 * 与后端 dto.GradeView 逐字段对齐。
 * BigDecimal→number，LocalDateTime→string，可空字段→| null。
 * 学生视图（/grades/my、学生分页）中 rejectReason 恒为 null（后端脱敏）。
 */
export interface GradeView {
  id: number
  enrollmentId: number
  studentId: number | null
  studentNo: string | null
  studentName: string | null
  teachingClassId: number | null
  courseId: number | null
  courseCode: string | null
  courseName: string | null
  credit: number | null
  usualScore: number | null
  experimentScore: number | null
  finalScore: number | null
  /** 原始总分：Σ(分数×权重)/100，HALF_UP 保留 1 位；必录项未齐为 null。 */
  totalScore: number | null
  gradePoint: number | null
  /** 有效总分：补考通过后按 60 计，否则等于 totalScore。 */
  effectiveTotal: number | null
  effectivePoint: number | null
  status: GradeStatus
  rejectReason: string | null
  makeupScore: number | null
  isMakeupPassed: number
  isRetake: number
  submittedAt: string | null
  publishedAt: string | null
}

/**
 * 与后端 entity.Grade 对齐：PUT /grades/{id}、submit、review、change、makeup 返回成绩实体本身。
 * 注意：实体不含 createdAt/updatedAt（brief 契约中提及但实际不存在，以实体为准）。
 */
export interface Grade {
  id: number
  enrollmentId: number
  usualScore: number | null
  experimentScore: number | null
  finalScore: number | null
  totalScore: number | null
  gradePoint: number | null
  status: GradeStatus
  rejectReason: string | null
  makeupScore: number | null
  isMakeupPassed: number
  submittedAt: string | null
  publishedAt: string | null
}

/** GET /grades/my（学生）：gpa 后端已算好（HALF_UP 2 位）；名次仅在已有已发布成绩时返回，暂无成绩为 null，前端显示「暂无排名」。 */
export interface MyGradesView {
  grades: GradeView[]
  gpa: number
  classRank: number | null
  majorRank: number | null
}

/** PUT /grades/{id} 请求体（dto.ScoreInput）：权重为 0 的项传 null，后端亦会归一化。 */
export interface ScoreInput {
  usualScore: number | null
  experimentScore: number | null
  finalScore: number | null
}

/** POST /grades/{id}/review（dto.ReviewRequest）：驳回时 rejectReason 必填（≤255）。 */
export interface ReviewRequest {
  approved: boolean
  rejectReason?: string | null
}

/** POST /grades/{id}/change（dto.ChangeRequest）：仅 PUBLISHED，reason 必填（≤255），逐字段留痕。 */
export interface ChangeRequest extends ScoreInput {
  reason: string
}

/** POST /grades/{id}/makeup（dto.MakeupRequest）：仅 PUBLISHED 且 totalScore<60。 */
export interface MakeupRequest {
  makeupScore: number
}
