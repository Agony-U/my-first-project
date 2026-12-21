import http from '@/api/http'
import type { PageResult } from '@/types/api'
import type {
  ChangeRequest,
  Grade,
  GradeStatus,
  GradeView,
  MakeupRequest,
  MyGradesView,
  ReviewRequest,
  ScoreInput,
} from '@/types/grade'

/** 成绩分页参数：teachingClassId / status 可选过滤（学生端后端强制只回本人 PUBLISHED）。 */
export interface GradeListParams {
  page: number
  size: number
  teachingClassId?: number
  status?: GradeStatus
}

/** 分页列表：GET /grades → PageResult<GradeView>（ADMIN 全部 / TEACHER 本人班 / STUDENT 本人已发布）。 */
export function page(params: GradeListParams): Promise<PageResult<GradeView>> {
  return http.get<PageResult<GradeView>, PageResult<GradeView>>('/grades', { params })
}

/** 学生我的成绩：GET /grades/my → MyGradesView（GPA 后端已算好；排名当前 null）。 */
export function my(): Promise<MyGradesView> {
  return http.get<MyGradesView, MyGradesView>('/grades/my')
}

/** 保存草稿：PUT /grades/{id}（TEACHER，仅 DRAFT）→ Grade 实体。 */
export function saveDraft(id: number, dto: ScoreInput): Promise<Grade> {
  return http.put<Grade, Grade>('/grades/' + id, dto)
}

/** 提交审核：POST /grades/{id}/submit（TEACHER，DRAFT→SUBMITTED，必录项须齐全）→ Grade。 */
export function submit(id: number): Promise<Grade> {
  return http.post<Grade, Grade>('/grades/' + id + '/submit')
}

/** 教务审核：POST /grades/{id}/review（ADMIN，仅 SUBMITTED；驳回理由必填）→ Grade。 */
export function review(id: number, dto: ReviewRequest): Promise<Grade> {
  return http.post<Grade, Grade>('/grades/' + id + '/review', dto)
}

/** 修改已发布成绩：POST /grades/{id}/change（ADMIN，仅 PUBLISHED，理由必填，逐字段留痕）→ Grade。 */
export function change(id: number, dto: ChangeRequest): Promise<Grade> {
  return http.post<Grade, Grade>('/grades/' + id + '/change', dto)
}

/** 录入补考成绩：POST /grades/{id}/makeup（TEACHER，PUBLISHED 且总分<60）→ Grade。 */
export function makeup(id: number, dto: MakeupRequest): Promise<Grade> {
  return http.post<Grade, Grade>('/grades/' + id + '/makeup', dto)
}
