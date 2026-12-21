// 上课周次展示归一：无论存储值是否已带「周」后缀，统一输出「…周」，避免「1-16周周」叠字
export function formatWeeks(weeks?: string | null): string {
  if (!weeks) return ''
  const w = weeks.trim().replace(/周$/, '')
  return w ? `${w}周` : ''
}
