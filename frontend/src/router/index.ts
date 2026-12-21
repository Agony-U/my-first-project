import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import LoginView from '@/views/login/LoginView.vue'
import AdminHome from '@/views/admin/AdminHome.vue'
import Departments from '@/views/admin/Departments.vue'
import Majors from '@/views/admin/Majors.vue'
import Classes from '@/views/admin/Classes.vue'
import Students from '@/views/admin/Students.vue'
import Teachers from '@/views/admin/Teachers.vue'
import Courses from '@/views/admin/Courses.vue'
import Semesters from '@/views/admin/Semesters.vue'
import TeacherHome from '@/views/teacher/TeacherHome.vue'
import StudentHome from '@/views/student/StudentHome.vue'
import Forbidden403 from '@/views/error/Forbidden403.vue'
import NotFound404 from '@/views/error/NotFound404.vue'
import { pinia } from '@/stores'
import { homePathOf, useAuthStore } from '@/stores/auth'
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
        name: 'AdminHome',
        component: AdminHome,
        meta: { roles: ['ADMIN'], title: '首页', icon: 'HomeFilled' },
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
      { path: '403', name: 'Forbidden', component: Forbidden403, meta: { title: '无权限' } },
      { path: '404', name: 'NotFound', component: NotFound404, meta: { title: '页面不存在' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/404' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// 全局前置守卫：未登录 → /login；角色不符 → /403；已登录访问 /login → 按角色跳首页
router.beforeEach((to) => {
  const auth = useAuthStore(pinia)
  if (to.meta.public) {
    if (to.path === '/login' && auth.isLoggedIn) {
      const home = homePathOf(auth.role)
      return home === '/login' ? true : home
    }
    return true
  }
  if (!auth.isLoggedIn) {
    return '/login'
  }
  const roles = to.meta.roles
  if (roles && (!auth.role || !roles.includes(auth.role))) {
    return '/403'
  }
  return true
})

export default router
