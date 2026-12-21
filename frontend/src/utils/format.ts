// 可空数值（分数/绩点等）展示：null/undefined → 「—」，其余原样输出（后端已定精度，勿前端再算）
export function formatScore(value?: number | null): string {
  return value == null ? '—' : String(value)
}

// LocalDateTime 展示：去 T 截到秒；空 → 「—」
export function formatDateTime(value?: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

// 上课周次展示归一：无论存储值是否已带「周」后缀，统一输出「…周」，避免「1-16周周」叠字
export function formatWeeks(weeks?: string | null): string {
  if (!weeks) return ''
  const w = weeks.trim().replace(/周$/, '')
  return w ? `${w}周` : ''
}
