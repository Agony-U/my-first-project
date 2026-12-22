import http from '@/api/http'

/** 与后端 dto.stats.OverviewStats 逐字段对齐（均 number）。 */
export interface OverviewStats {
  studentCount: number
  teacherCount: number
  courseCount: number
  teachingClassCount: number
  /** 当前学期 SELECTED 选课数 */
  currentSemesterSelectedCount: number
  /** SUBMITTED 待审成绩数 */
  submittedGradeCount: number
  /** PENDING 待处理异议数 */
  pendingAppealCount: number
}

/** 与后端 dto.stats.DepartmentStats 逐字段对齐；无已发布成绩时 avgScore/passRate/avgGpa=null；率为百分比 0-100（2 位）。 */
export interface DepartmentStats {
  departmentId: number
  departmentName: string
  studentCount: number
  gradeCount: number
  avgScore: number | null
  passRate: number | null
  avgGpa: number | null
}

/** 与后端 dto.stats.StudentRankItem 逐字段对齐：rank 从 1 起，GPA 降序、同分按学号升序。 */
export interface StudentRankItem {
  rank: number
  studentId: number
  studentNo: string
  name: string
  gpa: number
  earnedCredits: number
}

/** 与后端 dto.stats.BucketCount 逐字段对齐：5 桶 <60/60-69/70-79/80-89/90-100（按 effectiveTotal）。 */
export interface BucketCount {
  label: string
  count: number
}

/** 与后端 dto.stats.ClassStats 逐字段对齐（ADMIN）。 */
export interface ClassStats {
  classId: number
  className: string
  studentCount: number
  ranking: StudentRankItem[]
  distribution: BucketCount[]
}

/** 与后端 dto.stats.CourseStats 逐字段对齐；无成绩 avgScore=null、率 0.00；courseName 可空。 */
export interface CourseStats {
  teachingClassId: number
  courseId: number
  courseName: string | null
  gradedCount: number
  avgScore: number | null
  passRate: number
  excellentRate: number
  distribution: BucketCount[]
}

/** 与后端 dto.stats.SemesterTrend 逐字段对齐；semesterName 可空；无成绩学期后端已跳过。 */
export interface SemesterTrend {
  semesterId: number
  semesterName: string | null
  gpa: number
}

/** 与后端 dto.stats.StudentMeStats 逐字段对齐；仅统计有已发布成绩的学生，暂无成绩时 classRank/majorRank 为 null。 */
export interface StudentMeStats {
  gpa: number
  earnedCredits: number
  classRank: number | null
  majorRank: number | null
  semesterTrend: SemesterTrend[]
}

/** GET /stats/overview（ADMIN）：仪表盘 7 指标。 */
export function overview(): Promise<OverviewStats> {
  return http.get<OverviewStats, OverviewStats>('/stats/overview')
}

/** GET /stats/by-department（ADMIN）：各学院平均分/及格率/平均 GPA。 */
export function byDepartment(): Promise<DepartmentStats[]> {
  return http.get<DepartmentStats[], DepartmentStats[]>('/stats/by-department')
}

/** GET /stats/by-class?classId（ADMIN）：班级 GPA 排名 + 分数分布。 */
export function byClass(classId: number): Promise<ClassStats> {
  return http.get<ClassStats, ClassStats>('/stats/by-class', { params: { classId } })
}

/** GET /stats/course?teachingClassId（ADMIN 或 TEACHER 本人班）：分布桶/平均分/及格率/优秀率。 */
export function course(teachingClassId: number): Promise<CourseStats> {
  return http.get<CourseStats, CourseStats>('/stats/course', { params: { teachingClassId } })
}

/** GET /stats/student/me（STUDENT 本人）：GPA/学分/班级与专业排名/学期趋势。 */
export function studentMe(): Promise<StudentMeStats> {
  return http.get<StudentMeStats, StudentMeStats>('/stats/student/me')
}

/** GET /stats/semester-trend（ADMIN）：各学期平均 GPA（跳过空学期）。 */
export function semesterTrend(): Promise<SemesterTrend[]> {
  return http.get<SemesterTrend[], SemesterTrend[]>('/stats/semester-trend')
}
