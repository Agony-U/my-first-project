const NO_REDIRECT_PATHS = new Set(['/login', '/403', '/404'])

/**
 * 校验登录后的回跳地址，防止开放重定向。
 * 仅接受以 / 开头、不以 // 开头的站内相对路径，且不以 /login 开头。
 */
export function sanitizeRedirect(raw: unknown): string | null {
  if (typeof raw !== 'string') {
    return null
  }
  const value = raw.trim()
  if (!value.startsWith('/') || value.startsWith('//')) {
    return null
  }
  if (value.toLowerCase().startsWith('/login')) {
    return null
  }
  // 反斜杠会被部分浏览器当作协议相对地址；控制字符一并拒绝
  if (value.includes('\\') || /[\u0000-\u001f]/.test(value)) {
    return null
  }
  return value
}

/** 未登录 / 401 跳转登录页时，是否值得把当前地址带进 redirect。 */
export function canCarryRedirect(path: string): boolean {
  return !NO_REDIRECT_PATHS.has(path)
}
