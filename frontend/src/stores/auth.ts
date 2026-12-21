import { defineStore } from 'pinia'
import { login as loginApi } from '@/api/auth'
import router from '@/router'
import type { Role, UserInfo } from '@/types/api'

const STORAGE_KEY = 'grade-auth'

interface PersistedAuth {
  token: string
  user: UserInfo | null
}

function loadPersisted(): PersistedAuth {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<PersistedAuth>
      if (
        parsed &&
        typeof parsed.token === 'string' &&
        parsed.token &&
        parsed.user &&
        typeof parsed.user === 'object' &&
        typeof parsed.user.role === 'string' &&
        ['ADMIN', 'TEACHER', 'STUDENT'].includes(parsed.user.role) &&
        typeof parsed.user.username === 'string' &&
        typeof parsed.user.realName === 'string'
      ) {
        return { token: parsed.token, user: parsed.user as UserInfo }
      }
    }
  } catch {
    // 持久化数据损坏时按未登录处理
  }
  return { token: '', user: null }
}

function persist(state: PersistedAuth) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
  } catch {
    // 隐私模式等写入失败时忽略，仅保持内存态
  }
}

/** 角色 → 首页路径。 */
export function homePathOf(role: Role | null | undefined): string {
  switch (role) {
    case 'ADMIN':
      return '/admin'
    case 'TEACHER':
      return '/teacher'
    case 'STUDENT':
      return '/student'
    default:
      return '/login'
  }
}

export const useAuthStore = defineStore('auth', {
  state: (): PersistedAuth => loadPersisted(),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    role: (state): Role | null => state.user?.role ?? null,
    homePath(): string {
      return homePathOf(this.role)
    },
  },
  actions: {
    async login(username: string, password: string) {
      const data = await loginApi(username, password)
      this.token = data.token
      this.user = data.user
      persist({ token: this.token, user: this.user })
    },
    clear() {
      this.token = ''
      this.user = null
      try {
        localStorage.removeItem(STORAGE_KEY)
      } catch {
        // 忽略存储异常
      }
    },
    logout() {
      this.clear()
      void router.push('/login')
    },
  },
})
