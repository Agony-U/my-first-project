import http from '@/api/http'
import type { AxiosResponse } from 'axios'
import { ElMessage } from 'element-plus'

/** 从 Content-Disposition filename*=UTF-8''… 解码中文文件名；失败回退前端定名。 */
function filenameOf(res: AxiosResponse<Blob>, fallback: string): string {
  const disposition = res.headers['content-disposition']
  if (typeof disposition === 'string') {
    const star = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(disposition)
    if (star?.[1]) {
      try {
        return decodeURIComponent(star[1].trim().replace(/^"|"$/g, ''))
      } catch {
        // 解码失败继续尝试普通 filename / 默认名
      }
    }
    const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(disposition)
    if (plain?.[1]) {
      return plain[1].trim()
    }
  }
  return fallback
}

/**
 * blob 下载约定（Task3 Minor#3）：拦截器对非 Result 响应返回完整 AxiosResponse，
 * 须以 http.get<Blob, AxiosResponse<Blob>> 声明并取 .data；
 * createObjectURL → a.download → click → revokeObjectURL。
 * HTTP 4xx 的 blob 包裹 JSON 错误由 http 拦截器读文本解析 message 提示。
 */
async function download(url: string, params: Record<string, number> | undefined, fallback: string): Promise<void> {
  const res = await http.get<Blob, AxiosResponse<Blob>>(url, { params, responseType: 'blob' })
  const blob = res.data
  // 容错：HTTP 200 但 JSON 体（理论上不应出现）时读文本解析 message 提示
  if (blob.type.includes('json')) {
    let message = '导出失败'
    try {
      const parsed = JSON.parse(await blob.text()) as { message?: string }
      if (parsed.message) {
        message = parsed.message
      }
    } catch {
      // 解析失败保留默认提示
    }
    ElMessage.error(message)
    return
  }
  const objectUrl = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = objectUrl
  a.download = filenameOf(res, fallback)
  a.click()
  URL.revokeObjectURL(objectUrl)
}

/** GET /exports/grades?teachingClassId（ADMIN 或 TEACHER 本人班）→ 班级成绩表 .xlsx。 */
export function exportClassGrades(teachingClassId: number): Promise<void> {
  return download('/exports/grades', { teachingClassId }, '班级成绩表.xlsx')
}

/** GET /exports/transcript（STUDENT 本人）→ 个人成绩单 .xlsx。 */
export function exportTranscript(): Promise<void> {
  return download('/exports/transcript', undefined, '成绩单.xlsx')
}