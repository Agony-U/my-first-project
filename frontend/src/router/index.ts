import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import LoginView from '@/views/login/LoginView.vue'
// 统计与仪表盘（Task11）
import Dashboard from '@/views/admin/Dashboard.vue'
import SchoolStats from '@/views/admin/SchoolStats.vue'
import ClassStats from '@/views/teacher/ClassStats.vue'
import Transcript from '@/views/student/Transcript.vue'
import Departments from '@/views/admin/Departments.vue'
import Majors from '@/views/admin/Majors.vue'
import Classes from '@/views/admin/Classes.vue'
import Students from '@/views/admin/Students.vue'
import Teachers from '@/views/admin/Teachers.vue'
import Courses from '@/views/admin/Courses.vue'
import Semesters from '@/views/admin/Semesters.vue'
import TeachingClasses from '@/views/admin/TeachingClasses.vue'
import Enrollments from '@/views/admin/Enrollments.vue'
import TeacherHome from '@/views/teacher/TeacherHome.vue'
import StudentHome from '@/views/student/StudentHome.vue'
import SelectionCenter from '@/views/student/SelectionCenter.vue'
import MySchedule from '@/views/student/MySchedule.vue'
// 成绩管理（Task9）
import MyClasses from '@/views/teacher/MyClasses.vue'
import GradeEntry from '@/views/teacher/GradeEntry.vue'
import TeacherAppeals from '@/views/teacher/Appeals.vue'
import GradeReview from '@/views/admin/GradeReview.vue'
import AdminAppeals from '@/views/admin/Appeals.vue'
import OperationLogs from '@/views/admin/OperationLogs.vue'
import MyGrades from '@/views/student/MyGrades.vue'
import StudentAppeals from '@/views/student/Appeals.vue'
import Forbidden403 from '@/views/error/Forbidden403.vue'
import NotFound404 from '@/views/error/NotFound404.vue'
import { pinia } from '@/stores'
import { homePathOf, useAuthStore } from '@/stores/auth'
import { canCarryRedirect, sanitizeRedirect } from '@/utils/redirect'
import type { Role } from '@/types/api'

declare module 'vue-router' {
  interface RouteMeta {
    /** 无需登录即可访问 */
    public?: boolean
    /** 允许访问的角色；缺省表示任意已登录用户 */
    roles?: Role[]
    /** 页面标题（顶栏/菜单） */
    title?: string
    /** 菜单图标（全局注册的 Element Plus 图标组件名）；带 icon+title 的子路由才进菜单 */
    icon?: string
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: LoginView,
    meta: { public: true, title: '登录' },
  },
  {
    path: '/',
    component: MainLayout,
    redirect: () => {
      const auth = useAuthStore(pinia)
      return auth.isLoggedIn ? homePathOf(auth.role) : '/login'
    },
    children: [
      {
        path: 'admin',
        redirect: '/admin/dashboard',
      },
      // 统计前端（Task11）：数据仪表盘 / 学院统计（ADMIN）
      {
        path: 'admin/dashboard',
        name: 'AdminDashboard',
        component: Dashboard,
        meta: { roles: ['ADMIN'], title: '数据仪表盘', icon: 'Odometer' },
      },
      {
        path: 'admin/school-stats',
        name: 'AdminSchoolStats',
        component: SchoolStats,
        meta: { roles: ['ADMIN'], title: '学院统计', icon: 'PieChart' },
      },
      // 基础数据管理（Task5）：URL 位于 /admin/ 下，菜单按 meta.icon/title/roles 自动生成
      {
        path: 'admin/departments',
        name: 'AdminDepartments',
        component: Departments,
        meta: { roles: ['ADMIN'], title: '学院管理', icon: 'OfficeBuilding' },
      },
      {
        path: 'admin/majors',
        name: 'AdminMajors',
        component: Majors,
        meta: { roles: ['ADMIN'], title: '专业管理', icon: 'Collection' },
      },
      {
        path: 'admin/classes',
        name: 'AdminClasses',
        component: Classes,
        meta: { roles: ['ADMIN'], title: '班级管理', icon: 'School' },
      },
      {
        path: 'admin/students',
        name: 'AdminStudents',
        component: Students,
        meta: { roles: ['ADMIN'], title: '学生管理', icon: 'User' },
      },
      {
        path: 'admin/teachers',
        name: 'AdminTeachers',
        component: Teachers,
        meta: { roles: ['ADMIN'], title: '教师管理', icon: 'Avatar' },
      },
      {
        path: 'admin/courses',
        name: 'AdminCourses',
        component: Courses,
        meta: { roles: ['ADMIN'], title: '课程管理', icon: 'Notebook' },
      },
      {
        path: 'admin/semesters',
        name: 'AdminSemesters',
        component: Semesters,
        meta: { roles: ['ADMIN'], title: '学期管理', icon: 'Calendar' },
      },
      // 选课业务（Task7）：开课管理 / 选课结果（ADMIN）
      {
        path: 'admin/teaching-classes',
        name: 'AdminTeachingClasses',
        component: TeachingClasses,
        meta: { roles: ['ADMIN'], title: '开课管理', icon: 'Reading' },
      },
      {
        path: 'admin/enrollments',
        name: 'AdminEnrollments',
        component: Enrollments,
        meta: { roles: ['ADMIN'], title: '选课结果', icon: 'List' },
      },
      {
        path: 'teacher',
        name: 'TeacherHome',
        component: TeacherHome,
        meta: { roles: ['TEACHER'], title: '首页', icon: 'HomeFilled' },
      },
      {
        path: 'student',
        name: 'StudentHome',
        component: StudentHome,
        meta: { roles: ['STUDENT'], title: '首页', icon: 'HomeFilled' },
      },
      // 学生选课（Task7）：选课中心 / 我的课表（STUDENT）
      {
        path: 'student/selection',
        name: 'StudentSelection',
        component: SelectionCenter,
        meta: { roles: ['STUDENT'], title: '选课中心', icon: 'ShoppingCart' },
      },
      {
        path: 'student/schedule',
        name: 'StudentSchedule',
        component: MySchedule,
        meta: { roles: ['STUDENT'], title: '我的课表', icon: 'Grid' },
      },
      // 成绩业务（Task9）：教师录入/异议、教务审核/改分/异议/操作日志、学生成绩/异议
      {
        path: 'teacher/my-classes',
        name: 'TeacherMyClasses',
        component: MyClasses,
        meta: { roles: ['TEACHER'], title: '我的教学班', icon: 'Reading' },
      },
      {
        // 不带 icon：不进侧栏菜单，仅从「我的教学班」行按钮带 query 进入
        path: 'teacher/grade-entry',
        name: 'TeacherGradeEntry',
        component: GradeEntry,
        meta: { roles: ['TEACHER'], title: '成绩录入' },
      },
      {
        path: 'teacher/appeals',
        name: 'TeacherAppeals',
        component: TeacherAppeals,
        meta: { roles: ['TEACHER'], title: '成绩异议', icon: 'ChatDotSquare' },
      },
      // 统计前端（Task11）：班级统计（TEACHER 本人班）
      {
        path: 'teacher/class-stats',
        name: 'TeacherClassStats',
        component: ClassStats,
        meta: { roles: ['TEACHER'], title: '班级统计', icon: 'TrendCharts' },
      },
      {
        path: 'admin/grade-review',
        name: 'AdminGradeReview',
        component: GradeReview,
        meta: { roles: ['ADMIN'], title: '成绩审核', icon: 'Finished' },
      },
      {
        path: 'admin/appeals',
        name: 'AdminAppeals',
        component: AdminAppeals,
        meta: { roles: ['ADMIN'], title: '成绩异议', icon: 'ChatDotSquare' },
      },
      {
        path: 'admin/operation-logs',
        name: 'AdminOperationLogs',
        component: OperationLogs,
        meta: { roles: ['ADMIN'], title: '操作日志', icon: 'Document' },
      },
      {
        path: 'student/my-grades',
        name: 'StudentMyGrades',
        component: MyGrades,
        meta: { roles: ['STUDENT'], title: '我的成绩', icon: 'DataAnalysis' },
      },
      // 统计前端（Task11）：成绩单打印页（STUDENT）
      {
        path: 'student/transcript',
        name: 'StudentTranscript',
        component: Transcript,
        meta: { roles: ['STUDENT'], title: '成绩单', icon: 'Printer' },
      },
      {
        path: 'student/appeals',
        name: 'StudentAppeals',
        component: StudentAppeals,
        meta: { roles: ['STUDENT'], title: '我的异议', icon: 'ChatDotSquare' },
      },
      { path: '403', name: 'Forbidden', component: Forbidden403, meta: { title: '无权限' } },
      { path: '404', name: 'NotFound', component: NotFound404, meta: { title: '页面不存在' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/404' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(_to, _from, savedPosition) {
    // 浏览器前进/后退优先恢复位置，其余页面切换一律回到顶部
    return savedPosition ?? { top: 0 }
  },
})

// 全局前置守卫：未登录 → /login；角色不符 → /403；已登录访问 /login → 按角色跳首页
router.beforeEach((to) => {
  const auth = useAuthStore(pinia)
  if (to.meta.public) {
    if (to.name === 'Login' && auth.isLoggedIn) {
      // 已登录访问 /login：?redirect= 仅接受站内路径，优先回跳，否则回角色首页
      const redirect = sanitizeRedirect(to.query.redirect)
      if (redirect) {
        return redirect
      }
      const home = homePathOf(auth.role)
      return home === '/login' ? true : home
    }
    return true
  }
  if (!auth.isLoggedIn) {
    // 登录页/403/404 不携带 redirect，避免登录后回到错误页或形成循环
    if (canCarryRedirect(to.path)) {
      return { path: '/login', query: { redirect: to.fullPath } }
    }
    return '/login'
  }
  const roles = to.meta.roles
  if (roles && (!auth.role || !roles.includes(auth.role))) {
    return '/403'
  }
  return true
})

// 路由切换后同步浏览器标签页标题
router.afterEach((to) => {
  const title = to.meta.title
  document.title = title ? title + ' · 大学成绩管理系统' : '大学成绩管理系统'
})

export default router
